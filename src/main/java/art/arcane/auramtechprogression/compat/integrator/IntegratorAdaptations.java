package art.arcane.auramtechprogression.compat.integrator;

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

import java.util.function.Predicate;

public final class IntegratorAdaptations {
    private static final Id SKILL = Id.parse(IntegratorProgress.SKILL.toString());

    private IntegratorAdaptations() {}

    public enum Perk {
        FOOT("press_momentum", "Foot Switch", "squeezer", "press/landing", "Land on a working Squeezer.",
                "A Squeezer sends a 10-tick comparator pulse of 5 for a jump or 15 for a fall.",
                "Tap with an empty off hand to teach it. Stay within 64 blocks. Tap with a stick offhand to clear it.",
                "Tap again to record up to 8 landings. Tap to lock. Repeat with less than 5 seconds between landings to send 15.",
                "Play the code on a pressure plate wired to the lock with redstone dust."),
        AMBER("resin_tempering", "Amber Snapshot", "drying_basin", "cast/menril", "Cast Menril resin in a Drying Basin.",
                "Save a card reading in crystallized Menril. Tap again to compare it.",
                "Tap a cable with one Crystallized Menril Block and a card in your off hand.",
                "Keep both in hand to freeze all inputs on failure. Hold a stick instead of the card to clear.",
                "Tap with an empty off hand to step back through the last 10 changes."),
        LENS("frugal_drives", "Variable Lens", "mechanical_squeezer", "batch/powered_press", "Run a Mechanical Squeezer with your own input.",
                "Pin a live card reading beside a mechanical machine.",
                "Hold a copy of a card on the grid in your off hand. Tap the machine to pin or unpin. Stay within 32 blocks.",
                "See which ingredient, power or output check stopped the machine.",
                "If the card fails, tap with a compass offhand to jump to its Reader. It must lead to one reachable Reader."),
        PROMISE("timed_strokes", "Batch Promise", "mechanical_drying_basin", "batch/powered_basin", "Finish a Mechanical Drying Basin batch with your own input.",
                "Make a card that turns true once for 20 ticks when a Mechanical Drying Basin finishes.",
                "Tap the basin with one blank card offhand. Stay within 64 blocks. Tap with a stick offhand to cancel.",
                "Tap more machines with that card to wait for all of them. Up to 8 machines.",
                "Restore power, then tap with a redstone torch offhand to restart only unfinished machines."),
        SURVEY("circuit_survey", "Circuit Survey", "wrench", "card/operator", "Make an operator card and install a Reader.",
                "Inspect a cable for parts, update rates and energy use.", "Tap a Logic Cable.",
                "Tap a Writer or Display, or hold an operator card in your off hand to trace the first failure.",
                "Tap a Writer or Display with a constant card offhand to test inputs one at a time without changing the grid. Use a number, true or false, or up to 64 characters of text.");

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String unlock;
        private final String control;
        private final String second;
        private final String third;

        Perk(String path, String name, String item, String proof, String unlock, String description, String control, String second, String third) {
            id = Id.of("auram", "integrator/" + path);
            this.name = name;
            this.item = Id.of("integrateddynamics", item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.control = control;
            this.second = second;
            this.third = third;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new IntegratorPerk(perk));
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
        boolean personal = IntegratorProgress.has(player, perk.proof)
                && (perk != Perk.SURVEY || IntegratorProgress.has(player, "part/reader"));
        return LegacyUnlocks.eligible(player, perk.id, personal);
    }

    static Predicate<BlockPos> access(ServerPlayer player, Perk perk) {
        var adaptation = AdaptApi.content().adaptation(perk.id).orElseThrow();
        var profile = AuramAdapt.profile(player);
        if (profile == null) return pos -> false;
        var actor = profile.player();
        var level = player.serverLevel();
        boolean claims = ModList.get().isLoaded("ftbchunks");
        return pos -> level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos) && (!claims || Claims.allows(player, pos, perk == Perk.FOOT || perk == Perk.PROMISE))
                && adaptation.canInteract(actor, new Loc(actor.world(), pos.getX(), pos.getY(), pos.getZ()));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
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

    private static final class IntegratorPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private IntegratorPerk(Perk perk) {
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
            lines.addLore(perk == Perk.AMBER ? "Sneak and left-click." : "Sneak and left-click with the Wrench.");
            lines.addLore(perk.control);
            lines.addLore(perk == Perk.PROMISE ? "Cost: One blank card. No cooldown." : "Use: Free. No cooldown.");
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
