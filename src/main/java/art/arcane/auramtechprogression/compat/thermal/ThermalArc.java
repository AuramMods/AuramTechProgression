package art.arcane.auramtechprogression.compat.thermal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;

import java.util.*;

import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.*;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.Perk.*;

final class ThermalArc {
    private record Patch(BlockPos pos, BlockState before, BlockState placed, UUID owner, long expiry, Vec3 flow) {}
    private static final Map<ServerLevel, Map<BlockPos, Patch>> TEMP = new HashMap<>();

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.LevelTickEvent event) -> {
            if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
            var active = TEMP.get(level);
            if (active == null || active.isEmpty() || level.getGameTime() % 10 != 0) return;
            for (var patch : List.copyOf(active.values())) {
                if (level.getGameTime() < patch.expiry || !level.hasChunkAt(patch.pos)) continue;
                restore(level, active, patch);
            }
        });
        bus.addListener((ChunkEvent.Unload event) -> {
            if (!(event.getLevel() instanceof ServerLevel level)) return;
            var active = TEMP.get(level);
            if (active == null || active.isEmpty()) return;
            var chunk = event.getChunk();
            for (var patch : List.copyOf(active.values())) {
                if (!chunk.getPos().equals(new net.minecraft.world.level.ChunkPos(patch.pos))) continue;
                active.remove(patch.pos);
                if (chunk.getBlockState(patch.pos).is(patch.placed.getBlock())) chunk.setBlockState(patch.pos, patch.before, false);
            }
        });
        bus.addListener((LevelEvent.Unload event) -> TEMP.remove(event.getLevel()));
    }

    private static void restore(ServerLevel level, Map<BlockPos, Patch> active, Patch patch) {
        active.remove(patch.pos);
        if (level.getBlockState(patch.pos).is(patch.placed.getBlock())) level.setBlockAndUpdate(patch.pos, patch.before);
    }

    private static boolean place(ServerPlayer player, BlockPos pos, BlockState state, Vec3 flow) {
        var level = player.serverLevel();
        var patches = TEMP.computeIfAbsent(level, ignored -> new HashMap<>());
        if (patches.size() >= 1024 || patches.containsKey(pos) || !level.isUnobstructed(state, pos, CollisionContext.empty())) return false;
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        if (!level.setBlock(pos, state, 2)) return false;
        if (ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP) || level.getBlockState(pos) != state) {
            if (level.getBlockState(pos) == state) snapshot.restore(true, true);
            return false;
        }
        patches.put(pos, new Patch(pos, snapshot.getReplacedBlock(), state, player.getUUID(), level.getGameTime() + 400, flow));
        level.updateNeighborsAt(pos, state.getBlock());
        return true;
    }

    static boolean freeze(ServerPlayer player, BlockPos start) {
        var level = player.serverLevel();
        boolean stairs = player.isShiftKeyDown();
        int required = stairs ? 2 : 1;
        if (!permits(player, PROCESS, required, start, true) || !level.getBlockState(start).is(Blocks.WATER)) return false;
        var flow = level.getFluidState(start).getFlow(level, start);
        if (flow.horizontalDistanceSqr() < 0.01) flow = Vec3.atLowerCornerOf(player.getDirection().getOpposite().getNormal());
        int placed = 0;
        for (int step = 0; step < (stairs ? 8 : 1); step++) {
            var pos = start.above(step).relative(player.getDirection().getClockWise(), step % 4 == 1 || step % 4 == 2 ? 1 : 0)
                    .relative(player.getDirection(), step % 4 >= 2 ? 1 : 0);
            if (!permits(player, PROCESS, required, pos, true)) break;
            var existing = level.getBlockState(pos);
            if (!existing.is(Blocks.WATER) && !(existing.isAir() && level.getBlockState(start.above(step)).is(Blocks.WATER))) break;
            if (!place(player, pos, Blocks.FROSTED_ICE.defaultBlockState(), flow)) break;
            placed++;
        }
        return placed > 0;
    }

    static boolean shatter(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        var active = TEMP.get(level);
        if (active == null || !permits(player, PROCESS, 3, pos, true)) return false;
        var patch = active.get(pos);
        if (patch == null || patch.flow == null || !patch.owner.equals(player.getUUID()) || !level.getBlockState(pos).is(Blocks.FROSTED_ICE)) return false;
        for (var part : List.copyOf(active.values())) {
            if (part.flow != null && part.owner.equals(patch.owner) && part.pos.closerThan(pos, 9) && permits(player, PROCESS, 3, part.pos, true))
                restore(level, active, part);
        }
        var center = Vec3.atCenterOf(pos);
        level.sendParticles(ParticleTypes.SPLASH, center.x, center.y, center.z, 50, 2, 1, 2, 0.2);
        for (var mob : level.getEntitiesOfClass(Monster.class, new AABB(pos).inflate(5))) {
            if (player.isAlliedTo(mob) || !permits(player, PROCESS, 3, mob.blockPosition(), true) || !player.hasLineOfSight(mob)) continue;
            mob.push(patch.flow.x * 1.4, 0.4, patch.flow.z * 1.4);
        }
        return true;
    }

    private static boolean pay(ServerPlayer player, boolean simulate) {
        var tool = player.getMainHandItem().getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
        return tool != null && tool.getEnergyStored() >= 200 && tool.extractEnergy(200, simulate) == 200;
    }

    static void discharge(ServerPlayer player, BlockPos start) {
        if (!permits(player, DRIVE, 1, start, true) || !pay(player, true)) return;
        var level = player.serverLevel();
        var ore = level.getBlockState(start);
        if (!ore.is(Tags.Blocks.ORES)) {
            if (permits(player, DRIVE, 3, start, true)) jump(player, level.getBlockEntity(start));
            return;
        }
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        queue.add(start);
        int lights = 0;
        while (!queue.isEmpty() && seen.size() < 128 && lights < 24) {
            var pos = queue.remove();
            if (!seen.add(pos) || !permits(player, DRIVE, 1, pos, true)) continue;
            var state = level.getBlockState(pos);
            if (state.is(ore.getBlock())) {
                for (var side : Direction.values()) queue.add(pos.relative(side));
            } else if (state.isAir() && place(player, pos, Blocks.LIGHT.defaultBlockState(), null)) {
                if (lights++ == 0 && !pay(player, false)) {
                    var active = TEMP.get(level);
                    restore(level, active, active.get(pos));
                    return;
                }
            }
        }
    }

    private static void jump(ServerPlayer player, BlockEntity target) {
        if (target == null) return;
        for (var side : Direction.values()) {
            var pos = target.getBlockPos().relative(side);
            if (!permits(player, DRIVE, 3, pos, true)) continue;
            var battery = player.level().getBlockEntity(pos);
            if (battery == null) continue;
            var source = battery.getCapability(ForgeCapabilities.ENERGY, side.getOpposite()).resolve().orElse(null);
            var sink = target.getCapability(ForgeCapabilities.ENERGY, side).resolve().orElse(null);
            if (source == null || sink == null || source == sink || sink.getEnergyStored() != 0) continue;
            int amount = sink.receiveEnergy(source.extractEnergy(2000, true), true);
            if (amount == 0 || !pay(player, false)) continue;
            int paid = source.extractEnergy(amount, false);
            int sent = sink.receiveEnergy(paid, false);
            if (sent < paid) source.receiveEnergy(paid - sent, false);
            return;
        }
    }

    static void shock(ServerPlayer player, Monster target) {
        if (!pay(player, true)) return;
        var hit = new HashSet<Monster>();
        while (target != null && hit.size() < 4 && target.getArmorValue() > 0 && !player.isAlliedTo(target)
                && permits(player, DRIVE, 2, target.blockPosition(), true)) {
            if (hit.isEmpty() && !pay(player, false)) return;
            hit.add(target);
            target.hurt(player.damageSources().playerAttack(player), 6);
            player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1, target.getZ(), 20, .4, .5, .4, .2);
            var previous = target;
            target = player.level().getEntitiesOfClass(Monster.class, target.getBoundingBox().inflate(4),
                    mob -> !hit.contains(mob) && mob.getArmorValue() > 0 && !player.isAlliedTo(mob) && previous.hasLineOfSight(mob))
                    .stream().min(Comparator.comparingDouble(previous::distanceToSqr)).orElse(null);
        }
    }
}
