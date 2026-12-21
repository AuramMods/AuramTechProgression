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

public final class MekanistAdaptations {
    private static final Id SKILL = Id.parse(MekanistProgress.SKILL.toString());

    private MekanistAdaptations() {}

    public enum Perk {
        WINDING("low_loss_winding", "Infusion Tap", "metallurgic_infuser", "work/infuse_metal", "Finish a metal infusion.",
                "Save leftover infusion in a Chemical Tank.",
                "Tap your Infuser with an empty tank. Swap with a full tank and a spare empty one offhand. Hold sticks offhand to choose a factory lane by count.",
                "Swap the buffer for a different infusion without dumping it.",
                "Feed each factory lane from a separate tank in your pack. Tap again to unlink.",
                "Uses the recipe\u2019s normal charge. Stay within 64 blocks. Turn factory sorting off."),
        FEED("screened_feed", "Ore Passport", "enrichment_chamber", "work/enrich", "Run an Enrichment Chamber.",
                "See which recipes turn your ore into ingots.",
                "Hold ore offhand and tap your machine with paper.",
                "Check your machines within eight blocks for missing gas, blocked slots or power problems.",
                "Tap with a clock instead to send one recipe batch to the first machine on the longest working route. If blocked, try a shorter route.",
                "Uses normal inputs and power."),
        MANIFOLD("parallel_manifold", "Gas Bank", "electrolytic_separator", "work/separate", "Split fluid in an Electrolytic Separator.",
                "Fill a portable Chemical Tank from a Separator outlet.",
                "Tap your Separator with the tank. Hold a torch offhand for the right outlet. Tap any block with gear offhand to refill it. Dock with a lever offhand.",
                "Refill compatible tools or breathing gear from the tank.",
                "Return unused gas to the same Separator outlet.",
                "Transfers only what fits. Repeat to move more."),
        SURVEY("survey_return", "Miner's Stencil", "digital_miner", "work/collected", "Sneak and left-click your Digital Miner empty-handed to collect mined output.",
                "Limit mining to a box between two corners.",
                "Use a stick to tap your Miner, then two corners. Tap the Miner with paper offhand to erase.",
                "Hold shears offhand to cut out a protected area inside the box.",
                "Hold a solid filler block offhand to queue up to eight boxes. Stock the Miner with the matching fillers.",
                "Uses normal mining power and one filler per replacement. Stay within 64 blocks. Reset and start a new search after edits."),
        BENCH("service_lamp", "Chemical Lock", "configurator", "work/service", "Use a Configurator on the side of your machine without sneaking.",
                "Locate a blocked connection on a Pressurized Tube.",
                "Tap a Pressurized Tube with a Configurator.",
                "Hold iron bars offhand to clamp or reopen just that tube.",
                "Hold a compatible Chemical Tank offhand to drain the tube. It reopens when empty.",
                "Transfers only what fits. Repeat to finish draining.");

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
            id = Id.of("auram", "mekanist/" + path);
            this.name = name;
            this.item = Id.of("mekanism", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new MekanistPerk(perk));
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
        return LegacyUnlocks.eligible(player, perk.id, MekanistProgress.has(player, perk.proof));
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

    private static final class MekanistPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private MekanistPerk(Perk perk) {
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
