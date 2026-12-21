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

public final class EnderAdaptations {
    private static final Id SKILL = Id.parse(EnderProgress.SKILL.toString());

    private EnderAdaptations() {}

    public enum Perk {
        DRAFT("furnace_draft", "Black Start", "stirling_generator", "generation", "Burn fuel in a Stirling Generator.",
                "Send up to 2,000 FE to a dead branch.",
                "Tap your generator with redstone. Add a redstone torch in your other hand to keep a reserve. Tap again to cancel.",
                "Save 2,000 FE for the next outage.",
                "Restart another branch each second as charge returns.",
                "Uses stored charge. Stay within 64 blocks."),
        ALLOY("crucible_control", "Alloy Lock", "conductive_alloy_ingot", "alloy", "Smelt an alloy.",
                "Spot the metal that spoils your mix.",
                "Tap your smelter with the finished alloy. Hold a Conduit Probe in your other hand to return strays or a hopper to toggle sorting.",
                "Send stray inputs back to the chest that supplied them.",
                "Route mixed deliveries by marking each smelter with its alloy.",
                "Only recent deliveries can go back. Keep the source connected."),
        MILL("balanced_rotor", "Conduit Lens", "conductive_alloy_grinding_ball", "ore", "Mill ore in a SAG Mill.",
                "Light the route from one output to storage.",
                "Tap your mill with a Conduit Probe. Hold a sample offhand to trace that output instead of the first one.",
                "Find the first blocked filter, color or full chest.",
                "Tap with a Yeta Wrench offhand to fix the first nonempty output's route through the facade.",
                "Repairs return blocking filters or turn off insertion into a full chest."),
        VAT("culture_clock", "Field Distillery", "vat", "operation/vat", "Ferment a batch in a VAT.",
                "Fill a portable can with the VAT\u2019s output.",
                "Tap your VAT or a fuel inlet with a fluid container. Hold a hopper in your other hand to leave a reserve.",
                "Pour fuel into a stalled engine or generator.",
                "Keep the can ready until the tank runs dry.",
                "Stay within 64 blocks for up to four minutes. Pick up the can to cancel."),
        BINDER("soul_impedance", "Long Shot", "ender_crystal", "operation/soul_binder", "Finish a Soul Binder recipe.",
                "Throw a Soul Vial to catch a wild creature.",
                "Use the vial in the air with a bow in your other hand.",
                "Recall the vial to your hand after a catch.",
                "Throw a filled vial to release the creature where it lands.",
                "Range: 24 blocks. Misses drop the vial."),
        SKY("storm_timing", "Obelisk Front", "weather_crystal", "operation/weather_obelisk", "Change the weather with an Obelisk.",
                "Limit the next Overworld weather change to your base.",
                "Tap your Obelisk with a firework. Tap again to cancel.",
                "First tap a spot with a clock and a firework offhand to center rain or clear sky there.",
                "Mark with a feather instead of a clock to steer wind toward that spot.",
                "Uses the usual rocket and fluid. Lasts five minutes. Stay within 64 blocks until launch.");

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
            id = Id.of("auram", "enderneering/" + path);
            this.name = name;
            this.item = Id.of("enderio", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new EnderPerk(perk));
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
        return LegacyUnlocks.eligible(player, perk.id, EnderProgress.has(player, perk.proof));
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

    private static final class EnderPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private EnderPerk(Perk perk) {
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
            lines.addLore(perk == Perk.BINDER ? perk.control : "Sneak and left-click. " + perk.control);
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
