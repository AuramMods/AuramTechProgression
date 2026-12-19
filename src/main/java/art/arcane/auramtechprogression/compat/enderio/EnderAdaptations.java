package art.arcane.auramtechprogression.compat.enderio;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class EnderAdaptations {
    private static final Id SKILL = Id.parse(EnderProgress.SKILL.toString());

    private EnderAdaptations() {}

    public enum Ability {
        DRAFT("furnace_draft", "Furnace Draft", "stirling_generator", "generation",
                "Burn fuel in your Stirling Generator. Fuel lasts longer in generators you own while you are online.",
                16, "+%d%% fuel burn duration"),
        ALLOY("crucible_control", "Crucible Control", "conductive_alloy_ingot", "operation/alloy_smelter",
                "Finish a batch in your Alloy Smelter. Its recipes cost less FE while you are online.",
                10, "%d%% less Alloy Smelter energy per job"),
        MILL("balanced_rotor", "Balanced Rotor", "conductive_alloy_grinding_ball", "operation/sag_mill",
                "Finish a batch in your SAG Mill. Your milling jobs cost less FE while you are online.",
                10, "%d%% less SAG Mill energy per job"),
        VAT("culture_clock", "Culture Clock", "vat", "operation/vat",
                "Finish fermenting a fluid in your VAT. Batches in your VAT finish sooner while you are online.",
                16, "%d%% shorter VAT batch time"),
        BINDER("soul_impedance", "Soul Impedance", "ender_crystal", "operation/soul_binder",
                "Complete a Soul Binder recipe in your workshop. Its batches cost less FE while you are online.",
                12, "%d%% less Soul Binder energy per job"),
        SKY("storm_timing", "Storm Timing", "weather_crystal", "operation/weather_obelisk",
                "Complete a weather change at your Weather Obelisk. It charges the next weather job faster while you are online.",
                20, "%d%% shorter Weather Obelisk charge time");

        final Id id;
        final String name;
        final Id item;
        final String evidence;
        final String description;
        final int percent;
        final String rankText;

        Ability(String path, String name, String item, String evidence, String description, int percent, String rankText) {
            this.id = Id.of("auram", "enderneering/" + path);
            this.name = name;
            this.item = Id.of("enderio", item);
            this.evidence = evidence;
            this.description = description;
            this.percent = percent;
            this.rankText = rankText;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (var ability : Ability.values()) {
            String key = "adaptation." + ability.id.path().replace('/', '.');
            messages.message(key + ".name", ability.name);
            messages.message(key + ".description", ability.description);
            registrar.adaptation(SKILL, ability.id, () -> new EnderneeringPerk(ability));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    private static int benefit(ServerPlayer player, Ability ability) {
        if (!GameplaySkillXp.eligible(player) || !EnderProgress.has(player, ability.evidence)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(ability.id)
                .map(perk -> Math.min(3, perk.getActiveLevel(profile.player())) * ability.percent).orElse(0);
    }

    public static int adjustedCost(BlockEntity machine, int original) {
        if (machine == null || original <= 1) return original;
        var key = BuiltInRegistries.BLOCK.getKey(machine.getBlockState().getBlock());
        if (!key.getNamespace().equals("enderio")) return original;
        Ability ability = switch (key.getPath()) {
            case "alloy_smelter" -> Ability.ALLOY;
            case "sag_mill" -> Ability.MILL;
            case "vat" -> Ability.VAT;
            case "soul_binder" -> Ability.BINDER;
            case "weather_obelisk" -> Ability.SKY;
            default -> null;
        };
        if (ability == null) return original;
        return Math.max(1, (int) Math.round(original * (1 - benefit(EnderProgress.owner(machine), ability) / 100.0)));
    }

    public static int fuelEfficiency(BlockEntity machine, int original) {
        int bonus = benefit(EnderProgress.owner(machine), Ability.DRAFT);
        return bonus == 0 ? original : (int) Math.min(Integer.MAX_VALUE, Math.round(original * (1 + bonus / 100.0)));
    }

    public static final class Unlocks {
        @Handle
        public void beforeLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced() || !(event.player() instanceof ModPlayerRef reference)) return;
            for (var ability : Ability.values()) {
                if (ability.id.equals(event.adaptation()) && !EnderProgress.has(reference.handle(), ability.evidence)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(ability.description), true);
                    return;
                }
            }
        }
    }

    private static final class EnderneeringPerk extends SimpleAdaptation<RankedConfig> {
        private final Ability ability;

        private EnderneeringPerk(Ability ability) {
            super(ability.id);
            this.ability = ability;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(ability.item).sprite(Id.of("auram", "gui/adaptation/" + ability.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(ability.rankText.formatted(Math.max(1, Math.min(level, 3)) * ability.percent));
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
