package art.arcane.auramtechprogression.compat.projectred;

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
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;

public final class ElectricianAdaptations {
    private static final Id SKILL = Id.parse(ElectricianProgress.SKILL.toString());

    private ElectricianAdaptations() {}

    public enum Perk {
        SERVICE("tool_service", "Tool Service", "projectred_core:screwdriver", "tool/adjusted",
                "Adjust a working gate or orientable machine with a screwdriver.",
                "%d%% chance to save one use of a Project Red screwdriver", 30, 50, 70),
        SURVEY("grid_surveyor", "Grid Surveyor", "projectred_core:multimeter", "meter/circuit",
                "Install a Project Red wire and use a Multimeter on a real circuit.",
                "Bundled strengths, plus orientation at II and volts/current at III", 1, 2, 3),
        CHARGE("charger_tuning", "Charger Tuning", "projectred_expansion:charging_bench", "charge/transferred",
                "Load a battery or electric screwdriver and let the Charging Bench transfer power.",
                "Up to %d charge units per input attempt", 18, 21, 24),
        PLOT("plotter_calibration", "Plotter Calibration", "projectred_fabrication:plotting_table", "ic/plotted",
                "Collect a finished photomask from the Plotting Table.",
                "%d W drawn per powered plotting tick", 90, 82, 75),
        ETCH("wafer_quality", "Wafer Quality", "projectred_fabrication:rough_silicon_wafer", "ic/die",
                "Collect a working die produced by the Lithography Table.",
                "%d%% defect chance per candidate on a rough wafer", 40, 30, 20),
        PACKAGE("packaging_rhythm", "Packaging Rhythm", "projectred_fabrication:packaging_table", "ic/packaged",
                "Collect a tested design packaged as a Fabricated Gate.",
                "%d powered ticks to package a gate", 360, 328, 300);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "electrician/" + path);
            this.name = name;
            this.item = Id.parse(item);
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
            if (!ModList.get().isLoaded(perk.item.namespace())) continue;
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new ElectricianPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    public static int benefit(LivingEntity actor, Perk perk) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)
                || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> perk.atRank(adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return ElectricianProgress.has(player, perk.proof)
                && (perk != Perk.SURVEY || ElectricianProgress.has(player, "wire/installed"));
    }

    public static boolean saveToolWear(ServerPlayer player) {
        int chance = benefit(player, Perk.SERVICE);
        return chance > 0 && player.getRandom().nextInt(100) < chance;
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

    private static final class ElectricianPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private ElectricianPerk(Perk perk) {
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
