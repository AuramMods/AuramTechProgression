package art.arcane.auramtechprogression.compat.engineer;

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

public final class EngineerAdaptations {
    private static final Id SKILL = Id.parse(EngineerProgress.SKILL.toString());

    private EngineerAdaptations() {}

    public enum Perk {
        WIRE("line_surveyor", "Line Crew", "wirecoil_copper", "wire/connection", "Connect two terminals with a wire.",
                "Preview sag, obstacles and your coil\u2019s longest span.",
                "Tap relays with the coil. Tap the last again to pull. Tap a wired end with a crate to send it across.",
                "Connect up to eight spans in one pull.",
                "Hang a trolley and carry a packed crate over a wire.",
                "One coil per span. Stay within 64 blocks."),
        COKE("coking_practice", "Creosote Trail", "coal_coke", "work/coal_coke", "Make Coal Coke in your Coke Oven.",
                "Light a long-burning signal on a fence post.",
                "Tap posts with a brush and a creosote bucket offhand. Tap an end with flint and steel. Hold a compass offhand for a storm trail.",
                "Light a fuse along up to 16 posts from either end.",
                "Chase the lights toward shelter in rain or thunder.",
                "One bucket per post. Burns for five minutes."),
        CLOCHE("glasshouse_timing", "Seed Library", "cloche", "work/cloche", "Harvest a crop in your Garden Cloche.",
                "Remember the seed and soil and use matching supplies to replant an empty Cloche.",
                "With a book and empty off hand, tap a planted Cloche and a single supply chest. Tap an empty Cloche with paper to plant.",
                "Tap a working Cloche with paper to swap the saved pair in after harvest.",
                "Tap a pantry chest with the book and a crop offhand. Swap only if it holds fewer than 16 of that crop.",
                "Put one seed in slot one and one soil block in slot two. Stay within 64 blocks."),
        SAMPLE("survey_drill_economy", "Core Survey", "sample_drill", "survey/sample", "Collect a finished Core Sample.",
                "Pin a Core Sample and its minerals on a map.",
                "Tap with the sample and a filled map offhand. Tap the wheel site with the map and a hammer offhand.",
                "Mark likely edges between different readings.",
                "Preview an Excavator at the wheel site and check the reachable deposit.",
                "Up to 32 samples per map. No cost."),
        CHARGE("charge_controller", "Storm Railgun", "charging_station", "work/charging_station", "Charge equipment at your Charging Station.",
                "Catch a strike in a metal round for an electric shot.",
                "Put a lightning rod on your Charging Station. Tap the station with one iron or steel rod before and after a strike. Shoot a hostile monster for 8 extra damage.",
                "Arc the shot to two more armored monsters within six blocks.",
                "Shoot the ground under open sky to draw the next strike within 16 blocks for five minutes.",
                "One strike per charged round. Normal Railgun costs."),
        DIESEL("diesel_metering", "Tow Motor", "biodiesel_bucket", "work/diesel_generator", "Power a load with your Diesel Generator.",
                "Winch a cart toward a higher rail.",
                "Tap a rail on a straight track with a biodiesel bucket. Sneak and use a lead on a cart without passengers.",
                "Tow up to five carts on the same track.",
                "Tap a solid platform beside the shaft instead of a rail to lift the cart straight up.",
                "One bucket per haul. Up to 32 blocks.");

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
            id = Id.of("auram", "engineer/" + path);
            this.name = name;
            this.item = Id.of("immersiveengineering", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new EngineerPerk(perk));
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
        return LegacyUnlocks.eligible(player, perk.id, EngineerProgress.has(player, perk.proof));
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

    private static final class EngineerPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private EngineerPerk(Perk perk) {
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
