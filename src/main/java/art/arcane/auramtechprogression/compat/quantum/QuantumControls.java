package art.arcane.auramtechprogression.compat.quantum;

import com.acikek.qcraft.block.quantum_computer.QuantumComputerBlockEntity;
import com.acikek.qcraft.world.state.QBlockData;
import com.acikek.qcraft.world.state.location.QBlockLocation;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.quantum.QuantumAdaptations.Perk.*;

public final class QuantumControls {
    private static final Map<ServerPlayer, QuantumControls> SESSIONS = new WeakHashMap<>();
    private static final Map<Item, QuantumAdaptations.Perk> ACTIONS = Map.ofEntries(
            Map.entry(Items.COMPASS, MINE), Map.entry(Items.PAPER, MINE), Map.entry(Items.MAP, MINE),
            Map.entry(Items.BOOK, IMPRINT), Map.entry(Items.CLOCK, IMPRINT), Map.entry(Items.STRING, IMPRINT),
            Map.entry(Items.GLASS_PANE, PAIR), Map.entry(Items.BELL, PAIR), Map.entry(Items.REPEATER, PAIR),
            Map.entry(Items.BLUE_ICE, ICE), Map.entry(Items.GOLD_NUGGET, ICE), Map.entry(Items.REDSTONE_TORCH, ICE),
            Map.entry(Items.CHEST, COOLANT), Map.entry(Items.TRIPWIRE_HOOK, COOLANT), Map.entry(Items.HOPPER, COOLANT));
    final Observations observations = new Observations();
    final Freight freight = new Freight();

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, QuantumControls::use);
        bus.addListener(QuantumControls::tick);
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> SESSIONS.remove(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> SESSIONS.remove(event.getEntity()));
    }

    static QuantumControls session(ServerPlayer player) { return SESSIONS.get(player); }

    static void tell(ServerPlayer player, String text) { player.sendSystemMessage(Component.literal(text)); }

    static boolean permitted(ServerPlayer player, BlockPos pos, boolean edit) {
        var level = player.serverLevel();
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos) && (!ModList.get().isLoaded("ftbchunks") || Claims.allows(player, pos, edit));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }

    private static void use(PlayerInteractEvent.RightClickBlock event) {
        var actor = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !actor.isShiftKeyDown() || !actor.canReach(event.getPos(), 0)
                || event.getUseItem() == Event.Result.DENY || event.getUseBlock() == Event.Result.DENY
                || !actor.getOffhandItem().is(com.acikek.qcraft.item.Items.OBSERVATION_ESSENCE.get())) return;
        var item = event.getItemStack().getItem();
        var perk = ACTIONS.get(item);
        var pos = event.getPos();
        if (perk == null) return;
        if (actor instanceof ServerPlayer player) {
            int rank = QuantumAdaptations.rank(player, perk);
            if (rank == 0 || !QuantumAdaptations.permits(player, perk, 1, pos, false)) return;
            var controls = SESSIONS.computeIfAbsent(player, ignored -> new QuantumControls());
            if (perk == ICE || perk == COOLANT) {
                if (!(player.level().getBlockEntity(pos) instanceof QuantumComputerBlockEntity computer)) return;
                controls.freight.use(player, computer, item, rank);
            } else controls.observations.use(player, QBlockData.get(player.serverLevel()), pos, event.getFace(), item, rank);
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    public static boolean held(ServerLevel level, QBlockLocation location) {
        if (SESSIONS.isEmpty()) return false;
        for (var player : level.players()) {
            var controls = session(player);
            if (controls != null && controls.observations.held(player, location)) return true;
        }
        return false;
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (!player.isAlive()) SESSIONS.remove(player);
        var controls = session(player);
        if (controls == null) return;
        controls.observations.tick(player);
        if (player.tickCount % 10 == 0) controls.freight.tick(player);
    }
}
