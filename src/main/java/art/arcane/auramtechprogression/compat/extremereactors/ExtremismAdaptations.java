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
import art.arcane.adapt.platform.value.Loc;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auram.compat.adapt.LegacyUnlocks;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

public final class ExtremismAdaptations {
    private static final Id SKILL = Id.parse(ExtremismProgress.SKILL.toString());

    private ExtremismAdaptations() {}

    public enum Perk {
        METERING("metered_fission", "Control Room", "basic_reactorcontrolrod", "reactor/passive", "Burn fuel and produce passive reactor power.",
                "Read fuel and waste levels through the casing. Check again to see the heat trend.",
                "Tap the reactor with a clock.",
                "Add a bell offhand to set or cancel an alarm at the next 100 °C mark.",
                "While the alarm rings, sneak and use the bell in the air with your main hand to stop the reactor and check the rods.",
                "Stay within 64 blocks. No cost."),
        WINDING("generator_winding", "Island Grid", "reinforced_reactorpowertapfe_active", "reactor/reinforced_passive", "Generate passive power in a Reinforced Reactor.",
                "Give an active power tap first claim on the buffer.",
                "Tap it with a redstone torch. Repeat to clear.",
                "Tap with a lever to cut other active taps below 20% charge. They reconnect at 40% or more.",
                "Mark other taps with redstone dust to restore them in order, one per second at 40% charge or more.",
                "Uses reactor power. Stay within 64 blocks."),
        INDUCTION("induction_trim", "Freewheel", "basic_turbinerotorblade", "turbine/power", "Use steam to generate turbine power.",
                "Coast through steam outages and see the spin time left.",
                "Tap with a clock to toggle coasting. Tap with redstone for a burst. Tap two turbines with a bucket to balance their steam.",
                "Trade spin for an emergency burst of up to 10,000 FE.",
                "Send spare steam to the slower turbine.",
                "Uses stored spin and steam. Stay within 64 blocks."),
        RECOVERY("recovery_circuit", "Closed Fuel Cycle", "blutonium_ingot", "reprocessor/blutonium_ingot", "Reprocess Cyanite into Blutonium.",
                "Track Cyanite from an output port to a Reprocessor.",
                "Tap both with Cyanite. Tap a chest with the same ingot to catch overflow. Mark fuel ports with Blutonium. Tap with a stick and Cyanite offhand to cancel.",
                "Send excess Cyanite to your marked chest.",
                "Send reclaimed fuel to the marked reactor with the least fuel.",
                "Moves your stock once per second within 64 blocks."),
        MIXING("mixer_calibration", "Coolant Reserve", "verderium_bucket", "fluidizer/mixing", "Mix two ingredients in a Fluidizer.",
                "Keep a finished batch out of the output pipes.",
                "Tap with a bucket and ice in your other hand. Tap a tank the same way to link it. Tap the Fluidizer again to release the reserve.",
                "Open the reserve when a linked tank falls below a quarter full.",
                "Link a second tank. Isolate a fast leak and supply the intact line first.",
                "Uses real output. Stay within 64 blocks.");

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String unlock;
        private final String control;
        private final String second;
        private final String third;
        private final String cost;

        Perk(String path, String name, String item, String proof, String unlock, String description, String control, String second, String third, String cost) {
            id = Id.of("auram", "extremism/" + path);
            this.name = name;
            this.item = Id.of("bigreactors", item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.control = control;
            this.second = second;
            this.third = third;
            this.cost = cost;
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
        if (!(actor instanceof ServerPlayer player) || !player.isAlive()
                || !GameplaySkillXp.eligible(player) || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id).map(adaptation -> {
            int active = adaptation.getActiveLevel(profile.player());
            return Math.min(3, Math.min(active, profile.skill(SKILL).adaptations().getOrDefault(perk.id, 0)));
        }).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        boolean personal = ExtremismProgress.has(player, perk.proof) && switch (perk) {
            case METERING -> ExtremismProgress.has(player, "reactor/burn");
            case INDUCTION -> ExtremismProgress.has(player, "turbine/steam");
            default -> true;
        };
        return LegacyUnlocks.eligible(player, perk.id, personal);
    }

    static boolean access(ServerPlayer player, Perk perk, BlockPos pos) {
        if (!player.blockPosition().closerThan(pos, 64)) return false;
        var adaptation = AdaptApi.content().adaptation(perk.id).orElseThrow();
        var profile = AuramAdapt.profile(player);
        if (profile == null) return false;
        var actor = profile.player();
        var level = player.serverLevel();
        boolean claims = ModList.get().isLoaded("ftbchunks");
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos) && (!claims || Claims.allows(player, pos))
                && adaptation.canInteract(actor, new Loc(actor.world(), pos.getX(), pos.getY(), pos.getZ()));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, Protection.EDIT_BLOCK, null);
        }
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
            lines.addLore(perk.description);
            if (level >= 2) lines.addLore(perk.second);
            if (level >= 3) lines.addLore(perk.third);
            lines.addLore(perk.unlock);
            lines.addLore("Sneak and left-click. " + perk.control);
            lines.addLore(perk.cost);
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
