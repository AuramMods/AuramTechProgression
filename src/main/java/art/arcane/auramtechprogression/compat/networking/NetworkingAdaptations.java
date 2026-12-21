package art.arcane.auramtechprogression.compat.networking;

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

public final class NetworkingAdaptations {
    private static final Id SKILL = Id.parse(NetworkingProgress.SKILL.toString());

    private NetworkingAdaptations() {}

    public enum Perk {
        CHARGE("charge_control", "Impact Survey", "charger", "compass/charged", "Put a compass in the Charger by hand and let it charge.",
                "Mark a meteorite bearing on a filled map.",
                "Tap with a Meteorite Compass and a map in your off hand.",
                "Take a second bearing from the side to mark the target chunk.",
                "Tap sky stone with an empty off hand to skip that crater.",
                "Free. No cooldown."),
        INSCRIBE("inscriber_efficiency", "Print Run", "inscriber", "inscriber/work", "Finish a recipe in your Inscriber.",
                "Check which prints a processor needs.",
                "Tap an Inscriber with the Network Tool and a processor or its circuit press in your off hand.",
                "Feed the matching presses from ME storage.",
                "Wait up to two minutes to send both prints and redstone to a free Inscriber.",
                "Uses grid stock and power for one set. Tap with a stick in your off hand to cancel."),
        BUS("bus_scheduling", "Priority Freight", "import_bus", "bus/transfer", "Move stock through your ME Bus.",
                "Reserve a stack for one export bus.",
                "Tap your configured bus with the Network Tool. Tap again to release it.",
                "Hold a redstone torch in your off hand to borrow stock for urgent jobs and queue replacements.",
                "Reserve mana or Source for a ritual with the matching cell and filter.",
                "Reserves the first filter within 64 blocks. Replacements use normal crafting costs."),
        MIGRATE("cell_migration", "Cold Storage", "io_port", "cell/migrate", "Transfer stock in your IO Port.",
                "See what will not fit between two cells.",
                "Tap an IO Port with the source cell in hand and a plain spare offhand to preview.",
                "At the IO Port, use a partitioned spare offhand to move the selected types.",
                "Tap your powered drive with the Network Tool and a spare offhand to move stock immediately. Empty hotbar cells take overflow.",
                "Free. No cooldown."),
        ASSEMBLE("assembler_tuning", "Craft Rescue", "molecular_assembler", "crafting/complete", "Finish an ME autocraft.",
                "Find the missing part or blocked pattern in your craft.",
                "Tap the crafting CPU with the Network Tool.",
                "Hold a missing part in your off hand to supply it.",
                "Tap another Pattern Provider with a stick offhand. Matching jobs reroute until 30 seconds after the CPU tap.",
                "Uses your parts and normal grid power. No cooldown."),
        REACH("signal_reach", "Work Order", "wireless_access_point", "wireless/open", "Open a linked Wireless Terminal.",
                "Order missing building blocks from your grid.",
                "Tap a build with the terminal. Hold a sample stack offhand for quantity or paper for a ready Schematicannon plan.",
                "Tap a chest with your off hand empty to mark it for delivery. Tap with a stick offhand to clear it.",
                "Mark a chest beside the cannon. Tap the cannon with your off hand empty to follow each shot.",
                "Uses terminal power and grid stock. Hold the terminal in range for up to 5 minutes.");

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
            id = Id.of("auram", "networking/" + path);
            this.name = name;
            this.item = Id.of("ae2", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new NetworkingPerk(perk));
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
        return LegacyUnlocks.eligible(player, perk.id, NetworkingProgress.has(player, perk.proof));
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

    private static final class NetworkingPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private NetworkingPerk(Perk perk) {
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
