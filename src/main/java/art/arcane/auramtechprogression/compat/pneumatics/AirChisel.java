package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.adapt.api.AdaptApi;
import art.arcane.adapt.platform.value.Loc;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.VisibilityFields;
import me.desht.pneumaticcraft.common.item.DrillBitItem;
import me.desht.pneumaticcraft.common.item.JackHammerItem;
import me.desht.pneumaticcraft.common.util.PneumaticCraftUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations.Perk.DRILL;

public final class AirChisel {
    private record Lift(UUID owner, BlockState state, long until, int rank) {}
    private static final Map<ServerLevel, Map<BlockPos, Lift>> LIFTS = new WeakHashMap<>();
    private static final int MOVE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private AirChisel() {}

    static void install() {
        AdaptActions.register(DRILL.id.toString(), AirChisel::offer, AirChisel::use);
        MinecraftForge.EVENT_BUS.addListener(AirChisel::tick);
        MinecraftForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level) LIFTS.remove(level);
        });
        MinecraftForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && event.getLevel() instanceof ServerLevel level) {
                var lifts = LIFTS.get(level);
                if (lifts != null) lifts.values().removeIf(lift -> lift.owner.equals(player.getUUID()));
            }
        });
    }

    private static Lift lift(ServerLevel level, BlockPos pos) {
        var lifts = LIFTS.get(level);
        return lifts == null ? null : lifts.get(pos);
    }

    public static boolean held(ServerLevel level, BlockPos pos, BlockState state) {
        var lift = lift(level, pos);
        return lift != null && lift.until > level.getGameTime() && lift.state == state;
    }

    private static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var lifts = LIFTS.get(level);
        if (lifts == null || lifts.isEmpty()) return;
        lifts.entrySet().removeIf(entry -> {
            var pos = entry.getKey();
            var lift = entry.getValue();
            if (lift.until <= level.getGameTime() || !level.hasChunkAt(pos) || level.getBlockState(pos) != lift.state) return true;
            if (level.getGameTime() % 5 != 0) return false;
            if (!(level.getPlayerByUUID(lift.owner) instanceof ServerPlayer player) || DRILL.rank(player) < lift.rank
                    || !permitted(player, pos, false)) return true;
            level.sendParticles(ParticleTypes.CLOUD, pos.getX() + .5, pos.getY() - .2, pos.getZ() + .5, 3, .25, .05, .25, .01);
            return false;
        });
    }

    private static boolean permitted(ServerPlayer player, BlockPos pos, boolean placing) {
        var level = player.serverLevel();
        if (!player.mayBuild() || !level.hasChunkAt(pos) || !level.isInWorldBounds(pos)
                || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos)) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        return AdaptApi.content().adaptation(DRILL.id).map(perk -> placing ? perk.getActiveBlockPlaceLevel(ref, target)
                : perk.getActiveBlockBreakLevel(ref, target)).orElse(0) > 0;
    }

    private static BlockPos target(ServerPlayer player) {
        double reach = PneumaticCraftUtils.getPlayerReachDistance(player);
        var start = player.getEyePosition();
        if (!VisibilityFields.loaded(player.serverLevel(), new AABB(start, start.add(player.getLookAngle().scale(reach))))) return null;
        return player.pick(reach, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    private static AdaptActions.Offer offer(ServerPlayer player) {
        var stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof JackHammerItem hammer)) return null;
        int rank = DRILL.rank(player);
        if (rank == 0) return null;
        var pos = target(player);
        if (pos == null) return null;
        var existing = lift(player.serverLevel(), pos);
        if (existing != null && !existing.owner.equals(player.getUUID())) return null;
        boolean slide = existing != null && rank >= 2 && player.getOffhandItem().is(Items.STICK);
        boolean strip = existing == null && rank == 3 && player.level().getBlockState(pos).is(Blocks.GRAVEL);
        int cost = existing == null ? 100 : slide ? 50 : 0;
        var air = BuddyHose.tank(stack);
        String label = strip ? "lift up to 5 gravel · 100 mL each" : slide ? "slide right · 50 mL" : existing == null ? "lift · 100 mL" : "lower";
        return new AdaptActions.Offer("Air Chisel · " + label, air != null && air.getAir() >= cost
                && hammer.getDrillBit(stack) != DrillBitItem.DrillBitType.NONE && permitted(player, pos, false));
    }

    static boolean use(ServerPlayer player, AdaptActions.Phase phase) {
        if (phase != AdaptActions.Phase.START) return false;
        var offer = offer(player);
        if (offer == null || !offer.ready()) return false;
        var level = player.serverLevel();
        var pos = target(player);
        if (pos == null) return false;
        var right = player.getDirection().getClockWise();
        var existing = lift(level, pos);
        int rank = DRILL.rank(player);
        if (existing != null) {
            if (rank >= 2 && player.getOffhandItem().is(Items.STICK)) move(player, pos, right, 50, existing);
            else move(player, pos, Direction.DOWN, 0, null);
        } else {
            boolean strip = rank == 3 && level.getBlockState(pos).is(Blocks.GRAVEL);
            var lifts = LIFTS.computeIfAbsent(level, ignored -> new HashMap<>());
            long count = lifts.values().stream().filter(value -> value.owner.equals(player.getUUID())).count();
            for (int index = 0; index < (strip ? 5 : 1) && count + index < 5; index++) {
                var from = pos.relative(right, index);
                if (!level.hasChunkAt(from) || lifts.containsKey(from)) break;
                var state = level.getBlockState(from);
                if (strip && (!state.is(Blocks.GRAVEL) || index > 0 && !visible(player, from))) break;
                if (!move(player, from, Direction.UP, 100, new Lift(player.getUUID(), state, level.getGameTime() + 200, index == 0 ? 1 : 3))) break;
            }
        }
        return false;
    }

    private static boolean visible(ServerPlayer player, BlockPos pos) {
        var start = player.getEyePosition();
        var end = pos.getCenter();
        var clipped = VisibilityFields.clippedEnd(player, start, end);
        return clipped != null && new AABB(pos).inflate(.01).contains(clipped);
    }

    private static boolean move(ServerPlayer player, BlockPos from, Direction direction, int cost, Lift next) {
        var level = player.serverLevel();
        var to = from.relative(direction);
        var stack = player.getMainHandItem();
        var air = BuddyHose.tank(stack);
        if (air == null || air.getAir() < cost || !permitted(player, from, false) || !permitted(player, to, true)
                || !level.isEmptyBlock(to) || !level.noCollision(new AABB(to)) || !level.getEntities(null, new AABB(to)).isEmpty()) return false;
        var state = level.getBlockState(from);
        var previous = lift(level, from);
        if (previous != null && previous.state != state || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.getDestroySpeed(level, from) < 0 || state.getPistonPushReaction() != PushReaction.NORMAL
                || !state.isCollisionShapeFullBlock(level, from) || !state.canSurvive(level, to)
                || !stack.isCorrectToolForDrops(state) || state.getBlock() instanceof FallingBlock && !state.is(Blocks.GRAVEL) && !state.is(Blocks.SAND)) return false;
        if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, from, state, player))
                || level.getBlockState(from) != state || !level.isEmptyBlock(to) || player.getMainHandItem() != stack) return false;
        var snapshot = BlockSnapshot.create(level.dimension(), level, to);
        if (!level.setBlock(to, state, MOVE)) return false;
        if (ForgeEventFactory.onBlockPlace(player, snapshot, direction) || player.getMainHandItem() != stack || level.getBlockState(to) != state
                || level.getBlockState(from) != state || air.getAir() < cost) {
            snapshot.restore(true, false);
            return false;
        }
        int before = air.getAir();
        if (cost > 0) air.addAir(-cost);
        if (before - air.getAir() != cost || !level.setBlock(from, Blocks.AIR.defaultBlockState(), MOVE)) {
            air.addAir(before - air.getAir());
            snapshot.restore(true, false);
            return false;
        }
        var lifts = LIFTS.get(level);
        lifts.remove(from);
        if (next != null) lifts.put(to, next);
        level.updateNeighborsAt(from, state.getBlock());
        level.updateNeighborsAt(to, state.getBlock());
        return true;
    }
}
