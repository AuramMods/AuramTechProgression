package art.arcane.auramtechprogression.compat.satiscraftory;

import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.satiscraftory.block.entity.*;
import art.arcane.satiscraftory.interaction.BeltTargeting;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.ModList;

import java.util.*;

import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.*;
import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.Perk.*;

final class FactoryFloor {
    private record Target(Perk perk, BlockPos pos, Direction face, String title) {}
    private static final Map<ServerPlayer, FactoryFloor> FLOORS = new WeakHashMap<>();
    final ProductionLine line = new ProductionLine();
    final Traffic traffic = new Traffic();
    final BeltCrew crew = new BeltCrew();

    static FactoryFloor active(BlockEntity device) {
        return FLOORS.isEmpty() ? null : FLOORS.get(OptimizationProgress.owner(device));
    }

    static FactoryFloor get(ServerPlayer player) {
        return FLOORS.computeIfAbsent(player, ignored -> new FactoryFloor());
    }

    static void install() {
        AdaptActions.register("optimization:line", player -> {
            var target = target(player);
            return target == null ? null : new AdaptActions.Offer(target.title, true);
        }, (player, phase) -> {
            if (phase != AdaptActions.Phase.START) return false;
            var target = target(player);
            if (target == null) return false;
            get(player).use(player, target);
            return true;
        });
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(FactoryFloor::tick);
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> FLOORS.remove(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> FLOORS.remove(event.getEntity()));
        bus.addListener((PlayerEvent.Clone event) -> FLOORS.remove(event.getOriginal()));
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var floor = FLOORS.get(player);
        if (floor == null) return;
        if (!player.isAlive()) { FLOORS.remove(player); return; }
        floor.crew.tick(player);
        floor.line.tick(player);
        floor.traffic.tick(player);
    }

    static boolean permitted(ServerPlayer player, BlockPos pos, boolean edit) {
        var level = player.serverLevel();
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos)
                && (!ModList.get().isLoaded("ftbchunks") || Claims.allows(player, pos, edit));
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }

    static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    static BlockEntity at(ServerPlayer player, BlockPos pos) {
        return permitted(player, pos, false) ? player.level().getBlockEntity(pos) : null;
    }

    static List<BlockEntity> connected(ServerPlayer player, BlockEntity start, Perk perk) {
        var pending = new ArrayDeque<BlockPos>();
        var visited = new HashSet<BlockPos>();
        var line = new ArrayList<BlockEntity>();
        pending.add(start.getBlockPos());
        while (!pending.isEmpty()) {
            var pos = pending.removeFirst();
            if (!visited.add(pos)) continue;
            var node = at(player, pos);
            if (node instanceof ConveyorEndBlockEntity end && end.getMasterPos() != null) {
                pending.add(end.getMasterPos());
                continue;
            }
            if (node == null || OptimizationProgress.owner(node) != player || !permits(player, perk, 1, pos, true)) continue;
            if (line.size() == 24) return List.of();
            line.add(node);
            for (var side : Direction.values()) pending.add(pos.relative(side));
            if (node instanceof ConveyorBlockEntity belt && belt.getEndPos() != null && permitted(player, belt.getEndPos(), false))
                pending.add(belt.getEndPos().relative(belt.getEndFacing()));
        }
        return line;
    }

    private static Target target(ServerPlayer player) {
        if (!player.getOffhandItem().is(Items.REDSTONE_TORCH)) return null;
        var hand = player.getMainHandItem();
        if (!player.level().hasChunksAt(player.blockPosition().offset(-6, 0, -6), player.blockPosition().offset(6, 0, 6))) return null;
        if (hand.is(Items.FEATHER) || hand.is(Items.LEAD) || hand.is(Items.SHEARS) || hand.is(Items.REPEATER)) {
            var hit = BeltTargeting.nearestBelt(player.level(), BeltTargeting.playerRay(player, 1));
            if (hit == null) return null;
            var pos = hit.belt().getBlockPos();
            if (hand.is(Items.FEATHER)) return offer(player, SALVAGE, pos, Direction.UP, 1, "Ride belt");
            if (hand.is(Items.LEAD)) return offer(player, SALVAGE, pos, Direction.UP, 3, "Transfer parcel");
            if (!player.canReach(pos, 0)) return null;
            return hand.is(Items.REPEATER) ? offer(player, RELEASE, pos, Direction.UP, 3, "Toggle bypass")
                    : offer(player, RELEASE, pos, Direction.UP, 1, "Lift or restore belt cargo");
        }
        if (!(player.pick(player.getBlockReach(), 1, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        var pos = hit.getBlockPos();
        var face = hit.getDirection();
        if (hand.is(Items.REDSTONE_LAMP) && player.level().getBlockState(pos).is(Blocks.REDSTONE_LAMP))
            return offer(player, THERMAL, pos, face, 3, "Link fault lamp");
        var node = at(player, pos);
        if (node == null || OptimizationProgress.owner(node) != player) return null;
        if (node instanceof CraftingMachineBlockEntity) {
            if (hand.is(Items.BOOK)) return offer(player, EFFICIENT, pos, face, 1, "Record production line");
            if (hand.is(Items.PAPER)) return offer(player, EFFICIENT, pos, face, player.isShiftKeyDown() ? 3 : 2,
                    player.isShiftKeyDown() ? "Switch back after " + hand.getCount() + " items" : "Drain inputs and switch line");
            if (hand.is(Items.HOPPER)) return offer(player, STAGING, pos, face, 1, "Toggle batch staging");
            if (player.isShiftKeyDown() && !hand.isEmpty()) return offer(player, STAGING, pos, face, 2, "Queue next recipe");
        }
        if (node instanceof SmelterBlockEntity && hand.is(Items.COMPASS)) return offer(player, THERMAL, pos, face, 2, "Follow smoke");
        if (node instanceof SmartSplitterBlockEntity) {
            if (hand.is(Items.COMPASS)) return offer(player, READOUT, pos, face, 1, "Trace queued item");
            if (hand.is(Items.LEVER)) return offer(player, READOUT, pos, face, 2, "Toggle overflow or clear mix");
            if (hand.is(Items.REDSTONE)) return offer(player, READOUT, pos, face, 3, "Set lane share: " + hand.getCount());
        }
        return null;
    }

    private static Target offer(ServerPlayer player, Perk perk, BlockPos pos, Direction face, int minimum, String title) {
        return permits(player, perk, minimum, pos, !player.getMainHandItem().is(Items.COMPASS))
                ? new Target(perk, pos, face, title) : null;
    }

    private void use(ServerPlayer player, Target target) {
        var node = at(player, target.pos);
        switch (target.perk) {
            case SALVAGE, RELEASE -> {
                if (node instanceof ConveyorBlockEntity belt) crew.use(player, belt);
            }
            case EFFICIENT, STAGING -> {
                if (node instanceof CraftingMachineBlockEntity machine) line.use(player, machine);
            }
            case THERMAL, READOUT -> traffic.use(player, node, target.pos, target.face);
        }
    }
}
