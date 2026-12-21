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
import art.arcane.adapt.platform.value.Loc;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auram.compat.adapt.LegacyUnlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

public final class ElectricianAdaptations {
    private static final Id SKILL = Id.parse(ElectricianProgress.SKILL.toString());

    private ElectricianAdaptations() {}

    public enum Perk {
        SERVICE("tool_service", "Live Bypass", "projectred_core:screwdriver", "tool/adjusted",
                "Keep a gate connected during repairs. Each bridge, release or swap costs one screwdriver use.", "Adjust a gate with a screwdriver.",
                "Sneak-use a screwdriver with redstone offhand to bridge a simple gate. Repeat to release.",
                "Sneak-use the screwdriver with a Buffer Gate offhand to lift a bridged single-output gate. Stay within 32 blocks to hold output.",
                "Sneak-use the screwdriver on the Buffer with a simple gate offhand. Hold both until inputs settle for a tick."),
        SURVEY("grid_surveyor", "Grid Surveyor", "projectred_core:multimeter", "meter/circuit",
                "Follow individual signals through bundled wiring.", "Probe a wired circuit with a Multimeter.",
                "Use a Multimeter to read all channels, connections and conductor load. Free, no cooldown.",
                "Hold dye offhand to trace that color back to its source on a bundled cable.",
                "Sneak while tracing to freeze the next pulse and compare branch arrival ticks for up to 10s."),
        CHARGE("charger_tuning", "Pocket Remote", "projectred_expansion:charging_bench", "charge/transferred",
                "Control distant levers and send bundled pulses.", "Charge a battery or screwdriver in a Charging Bench.",
                "Sneak-use a battery on a lever to link it. Use it in air to flip it within 64 blocks. Costs 10 charge.",
                "Sneak-use the battery on a bundled cable with dye offhand. Use it in air to pulse that color for 4 ticks.",
                "Use the battery in air with a book offhand to start or stop recording. Replay with paper offhand. Pay per step."),
        PLOT("plotter_calibration", "Mask Overlay", "projectred_fabrication:plotting_table", "ic/plotted",
                "Compare a photomask with a Fabricated Gate.", "Plot a photomask.",
                "Sneak-use the mask on the gate to project their layouts. Free, no cooldown.",
                "Red marks show crossed traces and missing gates. Check chat for coordinates.",
                "Hold paper offhand to list matching parts for a replacement."),
        ETCH("wafer_quality", "Test Bench", "projectred_fabrication:rough_silicon_wafer", "ic/die",
                "Replay recorded signals on a die without touching the live gate.", "Make a working die.",
                "Sneak-use a die on a Fabricated Gate to record 20 ticks. Use in air to test the first pulse for free.",
                "Use the die in air with a clock offhand to step through the recording one tick at a time.",
                "Use the die in air with paper offhand to save a passing 20-tick replay. Test later revisions against it."),
        PACKAGE("packaging_rhythm", "Socket Board", "projectred_fabrication:packaging_table", "ic/packaged",
                "Run a compatible spare beside a live Fabricated Gate.", "Package a Fabricated Gate.",
                "Sneak-use a spare on a live gate. Keep holding it within 32 blocks to compare outputs. Free.",
                "Sneak-use the spare on the gate with a lever offhand to switch the live output.",
                "Sneak-use the spare with a comparator offhand. A passing spare takes over if the original fails your saved test.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String description, String unlock, String... ranks) {
            id = Id.of("auram", "electrician/" + path);
            this.name = name;
            this.item = Id.parse(item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.ranks = ranks;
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

    static int rank(ServerPlayer player, Perk perk) {
        if (!GameplaySkillXp.eligible(player) || !player.isAlive() || !player.mayBuild()
                || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        int learned = profile.skill(SKILL).adaptations().getOrDefault(perk.id, 0);
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(3, Math.min(learned, adaptation.getActiveLevel(profile.player())))).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, ElectricianProgress.has(player, perk.proof));
    }

    static int at(ServerPlayer player, Perk perk, BlockPos pos) {
        int rank = rank(player, perk);
        if (rank == 0 || !ElectricianControls.permitted(player, pos, perk != Perk.SURVEY && perk != Perk.PLOT && perk != Perk.ETCH)) return 0;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(rank, adaptation.getActiveInteractLevel(ref, target))).orElse(0);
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
                    reference.handle().displayClientMessage(Component.literal(perk.unlock), true);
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
            lines.addLore(perk.unlock);
            for (int index = 0; index < Math.max(1, Math.min(3, level)); index++) {
                lines.addLore("I".repeat(index + 1) + ": " + perk.ranks[index]);
            }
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
