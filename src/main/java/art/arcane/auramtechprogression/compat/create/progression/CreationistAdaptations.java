package art.arcane.auramtechprogression.compat.create.progression;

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
import net.minecraft.world.level.block.entity.BlockEntity;

public final class CreationistAdaptations {
    private static final Id SKILL = Id.parse(CreationistProgress.SKILL.toString());

    private CreationistAdaptations() {}

    private enum Perk {
        MILL("millstone_clock", "Millstone Clock", "millstone", "work/mill",
                "Produce a genuine Millstone result. Your owned mills spend less time on future recipes.",
                "%d%% less time on paid Millstone recipes", 16),
        MIX("mixer_dwell", "Mixer Dwell", "mechanical_mixer", "work/mix",
                "Finish a Basin recipe with a powered Mixer. Your Mixer spends less time stirring each later batch.",
                "%d%% shorter Mixer dwell after reaching the Basin", 20),
        SPOUT("spout_metering", "Spout Metering", "spout", "fluid/fill",
                "Fill an item with a supplied Spout. Save some liquid after each later fill.",
                "Recover %d%% of the liquid spent on an item fill", 10),
        DISPATCH("dispatch_clock", "Dispatch Clock", "packager", "freight/pack",
                "Pack real stock in a Packager. Owned standalone redstone dispatches reset more quickly.",
                "%d fewer cooldown ticks after forming a redstone package", 4),
        AIR("air_metering", "Air Metering", "copper_backtank", "gear/air",
                "Use a charged Backtank underwater or with an air-powered tool. Reduce its future air cost.",
                "%d%% less air spent for a native Backtank charge", 20),
        TRAIN("rail_stoker", "Rail Stoker", "track_station", "rail/fuel",
                "Run a train on real fuel from its mounted storage. Future fuel lasts longer in trains you own.",
                "%d%% more powered ticks per consumed train fuel", 16),
        PRINT("printer_cadence", "Printer Cadence", "schematicannon", "build/paid_shot",
                "Build from a deployed schematic using your Schematicannon and real materials. Reduce its delay.",
                "%d%% less shot delay on a paid Schematicannon build", 20);

        final Id id;
        final String name;
        final Id item;
        final String proof;
        final String description;
        final String lore;
        final int step;

        Perk(String nameId, String name, String item, String proof, String description, String lore, int step) {
            id = Id.of("auram", "creationist/" + nameId);
            this.name = name;
            this.item = Id.of("create", item);
            this.proof = proof;
            this.description = description;
            this.lore = lore;
            this.step = step;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new CreationistPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    private static int benefit(ServerPlayer player, Perk perk) {
        if (!GameplaySkillXp.eligible(player) || !CreationistProgress.has(player, perk.proof)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(3, adaptation.getActiveLevel(profile.player())) * perk.step).orElse(0);
    }

    private static int shorten(int duration, int percent) {
        return duration <= 1 ? duration : Math.max(1, duration - (int) ((long) duration * percent / 100));
    }

    public static int millDuration(BlockEntity tile, int original) {
        return shorten(original, benefit(CreationistProgress.owner(tile), Perk.MILL));
    }

    public static int mixDuration(BlockEntity tile, int original) {
        return shorten(original, benefit(CreationistProgress.owner(tile), Perk.MIX));
    }

    public static int spoutRefund(BlockEntity tile, int charged) {
        return Math.min(Math.max(0, charged - 1), (int) ((long) charged * benefit(CreationistProgress.owner(tile), Perk.SPOUT) / 100));
    }

    public static int dispatchCooldown(BlockEntity tile, int original) {
        return Math.max(1, original - benefit(CreationistProgress.owner(tile), Perk.DISPATCH));
    }

    public static float airCharge(ServerPlayer player, float amount) {
        return amount * (1f - benefit(player, Perk.AIR) / 100f);
    }

    public static int fuelDuration(ServerPlayer player, int original) {
        return (int) Math.min(Integer.MAX_VALUE, original + (long) original * benefit(player, Perk.TRAIN) / 100);
    }

    public static int shotDelay(BlockEntity tile, int original) {
        return shorten(original, benefit(CreationistProgress.owner(tile), Perk.PRINT));
    }

    public static final class Unlocks {
        @Handle
        public void onLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced()
                    || !(event.player() instanceof ModPlayerRef reference)) return;
            for (Perk perk : Perk.values()) {
                if (!perk.id.equals(event.adaptation())) continue;
                if (!CreationistProgress.has(reference.handle(), perk.proof)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(perk.description), true);
                }
                return;
            }
        }
    }

    private static final class CreationistPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private CreationistPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.lore.formatted(Math.max(1, Math.min(level, 3)) * perk.step));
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
