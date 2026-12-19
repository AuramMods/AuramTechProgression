package art.arcane.auramtechprogression.compat.extremereactors;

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
import net.minecraft.world.entity.player.Player;

public final class ExtremismAdaptations {
    private static final Id SKILL = Id.parse(ExtremismProgress.SKILL.toString());

    private ExtremismAdaptations() {}

    public enum Perk {
        METERING("metered_fission", "Metered Fission", "basic_reactorcontrolrod", "reactor/passive",
                "Burn fuel and generate Forge Energy in a passively cooled Reactor.",
                "Reduce the Reactor's fuel charge by %d%%", 8, 16, 24),
        WINDING("generator_winding", "Generator Winding", "reinforced_reactorpowertapfe_active",
                "reactor/reinforced_passive", "Generate Forge Energy in a passively cooled Reinforced Reactor.",
                "Generate %d%% more passive Reactor energy", 8, 16, 24),
        INDUCTION("induction_trim", "Induction Trim", "basic_turbinerotorblade", "turbine/power",
                "Use steam to generate Forge Energy in a Turbine.",
                "Generate %d%% more Turbine energy for the same shaft load", 8, 16, 24),
        RECOVERY("recovery_circuit", "Recovery Circuit", "blutonium_ingot", "reprocessor/blutonium_ingot",
                "Reprocess Cyanite and water into Blutonium.",
                "Save %d FE per Reprocessor processing tick", 2, 4, 6),
        MIXING("mixer_calibration", "Mixer Calibration", "verderium_bucket", "fluidizer/mixing",
                "Finish a two-input Fluidizer recipe.",
                "Save %d base FE per Fluidizer processing tick before the bulk multiplier", 2, 4, 6);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "extremism/" + path);
            this.name = name;
            this.item = Id.of(ExtremismProgress.MOD, item);
            this.proof = proof;
            this.description = description;
            this.lore = lore;
            this.benefits = benefits;
        }

        private int atRank(int rank) {
            return rank <= 0 ? 0 : benefits[Math.min(rank, benefits.length) - 1];
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new ExtremismPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    public static int benefit(Player actor, Perk perk) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player) || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> perk.atRank(adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        if (!ExtremismProgress.has(player, perk.proof)) return false;
        return switch (perk) {
            case METERING -> ExtremismProgress.has(player, "reactor/burn");
            case INDUCTION -> ExtremismProgress.has(player, "turbine/steam");
            default -> true;
        };
    }

    public static final class Unlocks {
        @Handle
        public void onLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced()
                    || !(event.player() instanceof ModPlayerRef reference)) return;
            for (Perk perk : Perk.values()) {
                if (!perk.id.equals(event.adaptation())) continue;
                if (!available(reference.handle(), perk)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(perk.description), true);
                }
                return;
            }
        }
    }

    private static final class ExtremismPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private ExtremismPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.lore.formatted(perk.atRank(Math.max(1, level))));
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
