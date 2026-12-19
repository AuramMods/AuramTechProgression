package art.arcane.auramtechprogression.compat.forging;

import art.arcane.adapt.api.AdaptApi;
import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.asset.Icon;
import art.arcane.adapt.api.content.AdaptationConfig;
import art.arcane.adapt.api.content.SimpleAdaptation;
import art.arcane.adapt.api.content.StatLines;
import art.arcane.adapt.api.event.AdaptationLearnEvent;
import art.arcane.adapt.api.text.MessageBundle;
import art.arcane.adapt.mod.platform.entity.ModPlayerRef;
import art.arcane.adapt.platform.event.Handle;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public final class ForgingAdaptations {
    private static final Id SKILL = Id.parse(ForgingProgress.SKILL.toString());

    private ForgingAdaptations() {}

    private enum Ability {
        CADENCE("hammer_cadence", "Hammer Cadence", "pick_head_cast", "field/harvest",
                "Harvest a block with a suitable Tinker tool. Later successful harvests give you a short burst of Haste.",
                2, "%d seconds of Haste I on a successful harvest"),
        TEMPER("heat_treat", "Heat Treat", "hepatizon_ingot", "cast/metal",
                "Collect a cooled Iron or Copper tool part. Your use of Tinker equipment consumes less durability.",
                10, "%d%% less equipment wear on average"),
        PATCH("field_patch", "Field Patch", "repair_kit", "work/repair",
                "Repair one of your tools. Compatible repair kits applied directly to tools in your inventory repair more durability.",
                20, "%d%% more effective inventory repair kits"),
        DRAW("true_draw", "True Draw", "bow_limb_cast", "field/ranged",
                "Hit a hostile creature with a Tinker bow or crossbow. Your Tinker launchers shoot with less random spread.",
                20, "%d%% less random launcher spread"),
        PLATE("plate_temper", "Plate Temper", "chestplate_plating_cast", "gear/plate",
                "Make or cast Plate armor. Each intact Plate piece you wear takes some force out of melee and projectile hits.",
                4, "%d%% less impact damage per intact Plate piece"),
        TREAD("slime_tread", "Slime Tread", "sky_slime_ball", "travel/landing",
                "Take a fall in Traveler’s Boots or Slime Boots. These boots soften subsequent falls.",
                20, "%d%% less fall damage in Traveler’s Boots or Slime Boots");

        final Id id;
        final String name;
        final Id item;
        final String milestone;
        final String description;
        final int amount;
        final String rankText;

        Ability(String path, String name, String item, String milestone, String description, int amount, String rankText) {
            this.id = Id.of("auram", "forging/" + path);
            this.name = name;
            this.item = Id.of("tconstruct", item);
            this.milestone = milestone;
            this.description = description;
            this.amount = amount;
            this.rankText = rankText;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (var ability : Ability.values()) {
            String key = "adaptation." + ability.id.path().replace('/', '.');
            messages.message(key + ".name", ability.name);
            messages.message(key + ".description", ability.description);
            registrar.adaptation(SKILL, ability.id, () -> new ForgingPerk(ability));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    private static int benefit(LivingEntity actor, Ability ability) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || !ForgingProgress.has(player, ability.milestone)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(ability.id)
                .map(perk -> Math.min(3, perk.getActiveLevel(profile.player())) * ability.amount).orElse(0);
    }

    public static int wear(LivingEntity actor, int amount) {
        int percent = benefit(actor, Ability.TEMPER);
        if (amount <= 0 || percent == 0) return amount;
        long hundredthsSaved = (long) amount * percent;
        int saved = (int) (hundredthsSaved / 100);
        int remainder = (int) (hundredthsSaved % 100);
        if (remainder != 0 && actor.getRandom().nextInt(100) < remainder) saved++;
        return amount - saved;
    }

    public static int kitRepair(LivingEntity actor, int amount) {
        int percent = benefit(actor, Ability.PATCH);
        if (amount <= 0 || percent == 0) return amount;
        return (int) Math.min(Integer.MAX_VALUE, amount + ((long) amount * percent + 50) / 100);
    }

    public static float spread(LivingEntity actor, float inaccuracy) {
        int percent = benefit(actor, Ability.DRAW);
        return percent == 0 ? inaccuracy : inaccuracy * (1f - percent / 100f);
    }

    static void afterHarvest(ServerPlayer player) {
        int seconds = benefit(player, Ability.CADENCE);
        if (seconds == 0) return;
        var effect = player.getEffect(MobEffects.DIG_SPEED);
        if (effect == null || (effect.getAmplifier() == 0 && effect.getDuration() < 20)) {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, seconds * 20, 0, false, false));
        }
    }

    static float plate(ServerPlayer player, float amount) {
        int percent = benefit(player, Ability.PLATE);
        if (percent == 0) return amount;
        int pieces = 0;
        for (var armor : player.getArmorSlots()) {
            if (ForgingProgress.plate(armor)) pieces++;
        }
        return amount * (1f - pieces * percent / 100f);
    }

    static float landing(ServerPlayer player, float amount) {
        int percent = benefit(player, Ability.TREAD);
        return percent == 0 ? amount : amount * (1f - percent / 100f);
    }

    public static final class Unlocks {
        @Handle
        public void beforeLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced() || !(event.player() instanceof ModPlayerRef reference)) return;
            for (var ability : Ability.values()) {
                if (ability.id.equals(event.adaptation()) && !ForgingProgress.has(reference.handle(), ability.milestone)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(ability.description), true);
                    return;
                }
            }
        }
    }

    private static final class ForgingPerk extends SimpleAdaptation<RankedConfig> {
        private final Ability ability;

        private ForgingPerk(Ability ability) {
            super(ability.id);
            this.ability = ability;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(ability.item).sprite(Id.of("auram", "gui/adaptation/" + ability.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(ability.rankText.formatted(Math.max(1, Math.min(level, 3)) * ability.amount));
        }
    }

    public static final class RankedConfig extends AdaptationConfig {
        public RankedConfig() {
            initialCost = 1;
            baseCost = 2;
            maxLevel = 3;
        }
    }
}
