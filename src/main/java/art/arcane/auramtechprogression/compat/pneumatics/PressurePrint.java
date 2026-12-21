package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.VisibilityAccess;
import me.desht.pneumaticcraft.api.PNCCapabilities;
import me.desht.pneumaticcraft.api.tileentity.IAirHandlerMachine;
import me.desht.pneumaticcraft.common.block.entity.PressureTubeBlockEntity;
import me.desht.pneumaticcraft.common.block.entity.UVLightBoxBlockEntity;
import me.desht.pneumaticcraft.common.item.EmptyPCBItem;
import me.desht.pneumaticcraft.common.tubemodules.SafetyValveModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations.Perk.UV;

final class PressurePrint {
    private record Board(UUID item, long expires) {}
    private static final Map<ServerPlayer, Map<BlockPos, Board>> BOARDS = new WeakHashMap<>();

    private PressurePrint() {}

    static void install() {
        AdaptActions.register(UV.id.toString(), player -> {
            if (!exposed(player.getMainHandItem()) || UV.rank(player) == 0) return null;
            var tube = target(player);
            if (tube == null) return null;
            boolean lay = valve(tube) != null && UV.rank(player) >= 2;
            return new AdaptActions.Offer(lay ? "Pressure Print · lay 1 PCB for 60s" : "Pressure Print · trace leaks", true);
        }, PressurePrint::use);
        MinecraftForge.EVENT_BUS.addListener(PressurePrint::tick);
        MinecraftForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) BOARDS.remove(player);
        });
    }

    private static boolean exposed(ItemStack stack) {
        return stack.getItem() instanceof EmptyPCBItem && UVLightBoxBlockEntity.getExposureProgress(stack) > 0;
    }

    private static PressureTubeBlockEntity target(ServerPlayer player) {
        if (player.pick(5, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) return tube(player, hit.getBlockPos());
        return null;
    }

    private static PressureTubeBlockEntity tube(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof PressureTubeBlockEntity tube
                && level.mayInteract(player, pos) && VisibilityAccess.permits(player, UV.id, pos.getCenter()) ? tube : null;
    }

    private static SafetyValveModule valve(PressureTubeBlockEntity tube) {
        for (var side : Direction.values()) if (tube.getModule(side) instanceof SafetyValveModule module) return module;
        return null;
    }

    private static Map<BlockPos, IAirHandlerMachine> connected(ServerPlayer player, BlockPos start) {
        var queue = new ArrayDeque<BlockPos>();
        var network = new LinkedHashMap<BlockPos, IAirHandlerMachine>();
        queue.add(start);
        while (!queue.isEmpty() && network.size() < 64) {
            var pos = queue.remove();
            if (network.containsKey(pos) || player.distanceToSqr(pos.getCenter()) > 1024) continue;
            var tube = tube(player, pos);
            if (tube == null) continue;
            var tank = tube.getCapability(PNCCapabilities.AIR_HANDLER_MACHINE_CAPABILITY).orElse(null);
            if (tank == null) continue;
            network.put(pos, tank);
            for (var side : Direction.values()) {
                var next = pos.relative(side);
                if (!network.containsKey(next) && player.level().hasChunkAt(next) && tube.canConnectPneumatic(side)
                        && tube.getConnectedNeighbor(side) instanceof PressureTubeBlockEntity neighbor
                        && neighbor.canConnectPneumatic(side.getOpposite())) queue.add(next);
            }
        }
        return network;
    }

    static boolean use(ServerPlayer player, AdaptActions.Phase phase) {
        if (phase != AdaptActions.Phase.START || !exposed(player.getMainHandItem())) return false;
        int rank = UV.rank(player);
        var tube = target(player);
        if (rank == 0 || tube == null) return false;
        var pos = tube.getBlockPos();
        var level = player.serverLevel();
        int leaks = 0;
        for (var entry : connected(player, pos).entrySet()) {
            var tank = entry.getValue();
            if (tank.getSideLeaking() == null || tank.getAir() == 0) continue;
            var leak = entry.getKey();
            leaks++;
            level.sendParticles(player, ParticleTypes.END_ROD, true, leak.getX() + .5, leak.getY() + .6, leak.getZ() + .5, 16, .15, .2, .15, .02);
            if (leaks <= 5) player.sendSystemMessage(Component.literal("Leak at " + leak.toShortString() + " · " + tank.getSideLeaking().getName()));
        }
        player.displayClientMessage(Component.literal("Pressure Print · " + leaks + " leaks"), true);
        if (rank < 2 || valve(tube) == null || !player.mayBuild() || !level.isEmptyBlock(pos.above())) return false;
        var boards = BOARDS.computeIfAbsent(player, ignored -> new HashMap<>());
        if (boards.containsKey(pos) || boards.size() >= 4) return false;
        var item = new ItemEntity(level, pos.getX() + .5, pos.getY() + 1.05, pos.getZ() + .5, player.getMainHandItem().copyWithCount(1));
        item.setDeltaMovement(Vec3.ZERO);
        item.setPickUpDelay(25);
        item.setTarget(player.getUUID());
        if (!level.addFreshEntity(item)) return false;
        player.getMainHandItem().shrink(1);
        boards.put(pos, new Board(item.getUUID(), level.getGameTime() + 1200));
        return false;
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var boards = BOARDS.get(player);
        if (boards == null) return;
        var level = player.serverLevel();
        int rank = UV.rank(player);
        boards.entrySet().removeIf(entry -> {
            var pos = entry.getKey();
            var board = entry.getValue();
            var tube = tube(player, pos);
            return rank < 2 || !player.mayBuild() || board.expires <= level.getGameTime() || tube == null || valve(tube) == null
                    || player.distanceToSqr(pos.getCenter()) > 1024 || !(level.getEntity(board.item) instanceof ItemEntity item)
                    || !exposed(item.getItem()) || item.distanceToSqr(pos.getCenter()) > 1.5;
        });
        if (boards.isEmpty()) BOARDS.remove(player);
        for (var pos : boards.keySet()) {
            var tube = tube(player, pos);
            if (tube == null) continue;
            var tank = tube.getCapability(PNCCapabilities.AIR_HANDLER_MACHINE_CAPABILITY).orElse(null);
            if (tank == null) continue;
            float threshold = Math.min(valve(tube).getThreshold(), tank.getDangerPressure() * .95F);
            if (tank.getPressure() > threshold) vent(player, pos, tank, threshold);
            if (rank < 3 || boards.size() < 2 || player.tickCount % 4 != 0) continue;
            var network = connected(player, pos);
            if (network.keySet().stream().filter(boards::containsKey).count() > 1) {
                network.forEach((branch, air) -> vent(player, branch, air, air.getDangerPressure() * .9F));
            }
        }
    }

    private static void vent(ServerPlayer player, BlockPos pos, IAirHandlerMachine tank, float threshold) {
        int excess = AirFlow.excess(tank.getAir(), tank.getVolume(), threshold);
        if (excess == 0) return;
        tank.addAir(-excess);
        player.serverLevel().sendParticles(ParticleTypes.CLOUD, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, 3, .1, .1, .1, .03);
    }
}
