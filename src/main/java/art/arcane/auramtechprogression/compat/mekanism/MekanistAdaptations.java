package art.arcane.auramtechprogression.compat.mekanism;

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
import mekanism.api.Upgrade;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

public final class MekanistAdaptations {
    private static final Id SKILL = Id.parse(MekanistProgress.SKILL.toString());


    private MekanistAdaptations() {}

    private enum Ability {
        WINDING("low_loss_winding", "Low-Loss Winding", "metallurgic_infuser", "work/infuse",
                "Complete a paid Metallurgic Infuser batch. Infusers and infusing factories you own use less energy.",
                10, "%d%% less energy for infusing"),
        FEED("screened_feed", "Screened Feed", "enrichment_chamber", "work/enrich",
                "Complete a powered Enrichment Chamber batch. Your enrichment cycles need fewer powered ticks.",
                12, "%d%% fewer enrichment ticks"),
        MANIFOLD("parallel_manifold", "Parallel Manifold", "electrolytic_separator", "work/separate",
                "Split a batch in your Electrolytic Separator. It can then process more operations with enough energy and tank room.",
                1, "+%d possible separating operations per tick"),
        SURVEY("survey_return", "Survey Return", "digital_miner", "work/miner",
                "Collect a real Digital Miner result. Mining grants brief Haste near a Digital Miner you own.",
                3, "%d seconds of Haste I within 16 blocks of an active Miner"),
        BENCH("service_lamp", "Service Lamp", "configurator", "work/service",
                "Use the Configurator to inspect a supported side on a machine you own. These inspections grant temporary Night Vision.",
                15, "%d seconds of Night Vision after an inspection");

        final Id id;
        final String name;
        final Id item;
        final String evidence;
        final String description;
        final int perRank;
        final String rankText;

        Ability(String path, String name, String item, String evidence, String description, int perRank, String rankText) {
            this.id = Id.of("auram", "mekanist/" + path);
            this.name = name;
            this.item = Id.of("mekanism", item);
            this.evidence = evidence;
            this.description = description;
            this.perRank = perRank;
            this.rankText = rankText;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (var ability : Ability.values()) {
            String key = "adaptation." + ability.id.path().replace('/', '.');
            messages.message(key + ".name", ability.name);
            messages.message(key + ".description", ability.description);
            registrar.adaptation(SKILL, ability.id, () -> new MekanistPerk(ability));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    private static int benefit(ServerPlayer player, Ability ability) {
        if (!GameplaySkillXp.eligible(player) || !MekanistProgress.has(player, ability.evidence)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(ability.id)
                .map(perk -> Math.min(3, perk.getActiveLevel(profile.player())) * ability.perRank).orElse(0);
    }

    public static FloatingLong infusingEnergy(TileEntityMekanism tile, FloatingLong energy) {
        int percent = benefit(MekanistProgress.owner(tile), Ability.WINDING);
        return percent == 0 ? energy : energy.multiply((100 - percent) / 100.0);
    }

    public static int enrichingTicks(TileEntityMekanism tile, int ticks) {
        int percent = benefit(MekanistProgress.owner(tile), Ability.FEED);
        return Math.max(1, ticks - ticks * percent / 100);
    }

    public static int separatingOperations(TileEntityMekanism tile, int stock) {
        int bonus = benefit(MekanistProgress.owner(tile), Ability.MANIFOLD);
        return stock + Math.min(bonus, Math.max(0, (1 << Upgrade.SPEED.getMax()) - stock));
    }

    static void afterMining(ServerPlayer player, TileEntityMekanism tile) {
        int seconds = benefit(player, Ability.SURVEY);
        if (seconds == 0 || player.level() != tile.getLevel()
                || player.distanceToSqr(Vec3.atCenterOf(tile.getBlockPos())) > 256) return;
        var effect = player.getEffect(MobEffects.DIG_SPEED);
        if (effect == null || (effect.getAmplifier() == 0 && effect.getDuration() < 20)) {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, seconds * 20, 0, false, false));
        }
    }

    static void afterInspection(ServerPlayer player) {
        int seconds = benefit(player, Ability.BENCH);
        if (seconds > 0) player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, seconds * 20, 0, false, false));
    }

    public static final class Unlocks {
        @Handle
        public void beforeLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced() || !(event.player() instanceof ModPlayerRef reference)) return;
            for (var ability : Ability.values()) {
                if (ability.id.equals(event.adaptation()) && !MekanistProgress.has(reference.handle(), ability.evidence)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(ability.description), true);
                    return;
                }
            }
        }
    }

    private static final class MekanistPerk extends SimpleAdaptation<RankedConfig> {
        private final Ability ability;

        private MekanistPerk(Ability ability) {
            super(ability.id);
            this.ability = ability;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(ability.item).sprite(Id.of("auram", "gui/adaptation/" + ability.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(ability.rankText.formatted(Math.max(1, Math.min(level, 3)) * ability.perRank));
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
