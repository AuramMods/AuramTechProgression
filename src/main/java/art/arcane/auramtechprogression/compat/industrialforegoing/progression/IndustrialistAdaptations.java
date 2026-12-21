package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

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

public final class IndustrialistAdaptations {
    private static final Id SKILL = Id.parse(IndustrialistProgress.SKILL.toString());

    private IndustrialistAdaptations() {}

    public enum Perk {
        RUBBER("rubber_recovery", "Rubber Patch", "latex_processing_unit", "work/rubber", "Produce Tiny Dry Rubber.",
                "Spray latex into a water leak to plug it.",
                "Tap the wall beside a leak with a latex bucket. Tap the lower patch with shears to open or close it.",
                "Seal a leaking face up to three blocks square.",
                "Open a two-block passage that keeps water out.",
                "One bucket per sheet. No cooldown."),
        CHAMBER("chamber_timing", "Rescue Capsule", "dissolution_chamber", "tools/rescue_animal", "Capture an animal in a Mob Imprisonment Tool.",
                "Capture an injured animal to put out fire, restore air and heal up to 2 health.",
                "Sneak and use the tool on the animal.",
                "Sneak and left-click a barrel with the empty tool to link or unlink it. Leave slot one free for the next rescue.",
                "Put wheat in slot two. The tool returns to your pack at full health.",
                "Stay within 64 blocks. At rank III, one wheat heals up to 4 health each second."),
        BEDS("waterwise_beds", "Floating Farm", "hydroponic_bed", "farm/hydroponic", "Grow a crop in a Hydroponic Bed.",
                "Pack a planted bed with its crop, water and power.",
                "Tap the bed with a bowl. Use the tray on a block to plant. Put it in a chest boat or chest cart to grow. Tap a water tank with a bowl before planting a row over water.",
                "Grow the crop in a moving boat or cart.",
                "Unfold up to five trays from your pack over water and feed them from one tank.",
                "Stay within 8 blocks in transit. Growth costs 1,000 FE and 10 mB water every five seconds. Stay within 64 blocks of the tank and row."),
        LASER("laser_economy", "Laser Prospectus", "laser_drill", "laser/ore", "Produce ore in an Ore Laser Base.",
                "Read which ores a lens favors here at the current depth.",
                "Tap the base with a lens. Hold another offhand to compare. To set a switch, hold a stack of the target ore offhand instead.",
                "Compare two lenses at once.",
                "Swap the first lens with one in your pack when the base holds the target count.",
                "No charge. Keep the spare lens in your pack and stay within 64 blocks of the base."),
        BIOFUEL("diverse_brew", "Field Refinery", "bioreactor", "power/diverse", "Make Biofuel with three different ingredients.",
                "Pack Biofuel into a portable tool charger.",
                "Tap a Bioreactor with an empty bucket. Tap any block with the canister and a tool offhand, or tap a machine with the canister alone. Tap a crafting table with an empty bucket for a field batch.",
                "Clip the charge to a machine for an emergency run.",
                "Brew a charge at a crafting table with three different crops and water from your pack.",
                "A bucket holds 40,000 FE. A field batch uses one water bucket and yields 15,560 FE."),
        FREIGHT("freight_batching", "House Call", "item_transporter_type", "transport/items", "Deliver items with an Item Transporter.",
                "Call a packed shulker box from the barrel on a Transporter output.",
                "Tap the Transporter with a feather. Tap elsewhere with the feather to call a box. Tap with a packed box to return it.",
                "Return a shulker box with your haul.",
                "Place an empty box with a feather offhand to move the contents into it. The original box stays in the barrel.",
                "Use the first barrel slot. Stay within 64 blocks."),
        CHARGE("charge_recovery", "Tunnel Stride", "infinity_drill", "tools/mining", "Mine a block with an Infinity Drill or Saw.",
                "Stop your Infinity Drill one block before a fluid pocket.",
                "Tap with the drill and a torch offhand to toggle. Carry cobblestone offhand to lay a floor.",
                "Lay a floor and bridge gaps as you move.",
                "Tap with the armed drill and cobblestone offhand to cut up to three steps uphill and seal exposed fluid.",
                "Normal drill cost plus one cobblestone per block placed.");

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
            id = Id.of("auram", "industrialist/" + path);
            this.name = name;
            this.item = Id.of("industrialforegoing", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new IndustrialistPerk(perk));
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
        return LegacyUnlocks.eligible(player, perk.id, IndustrialistProgress.has(player, perk.proof));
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

    private static final class IndustrialistPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private IndustrialistPerk(Perk perk) {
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
            lines.addLore(perk == Perk.CHAMBER ? perk.control : "Sneak and left-click. " + perk.control);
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
