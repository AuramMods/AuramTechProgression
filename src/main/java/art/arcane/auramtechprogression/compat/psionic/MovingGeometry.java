package art.arcane.auramtechprogression.compat.psionic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.block.BlockConjured;
import vazkii.psi.common.block.tile.TileConjured;

import java.lang.ref.WeakReference;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.psionic.PsiControls.tell;
import static art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations.Perk.CONSTRUCT;

public final class MovingGeometry {
    private record Shape(BlockPos pos, WeakReference<TileConjured> tile, long expires) {
        boolean valid(ServerPlayer player, int rank) {
            return player.level().getGameTime() < expires && tile.get() != null && !tile.get().isRemoved()
                    && PsionicAdaptations.permits(player, CONSTRUCT, rank, pos, true) && player.level().getBlockEntity(pos) == tile.get();
        }
    }

    private Shape light;
    private Shape platform;
    private UUID follower;
    private boolean lift;

    public static void remember(SpellContext context, BlockPos pos, BlockState state, Number time) {
        if (!(context.caster instanceof ServerPlayer player) || context.focalPoint.level() != player.level()
                || !(player.level().getBlockEntity(pos) instanceof TileConjured tile)) return;
        if (!context.customData.containsKey("auram:prepared")) PsionicProgress.work(player, "construct/placed", 0, "casting", 0, 0);
        if (PsionicAdaptations.rank(player, CONSTRUCT) == 0) return;
        var geometry = PsiControls.session(player).geometry;
        long expires = time != null && time.intValue() > 0 ? player.level().getGameTime() + time.intValue() : Long.MAX_VALUE;
        var shape = new Shape(pos.immutable(), new WeakReference<>(tile), expires);
        if (state.getValue(BlockConjured.LIGHT)) {
            geometry.light = shape;
            geometry.follower = null;
        } else if (state.getValue(BlockConjured.SOLID)) geometry.platform = shape;
        geometry.lift = false;
    }

    void use(ServerPlayer player, Item item, int rank) {
        if (item == Items.STICK && light != null && light.valid(player, 1)) {
            var entity = PsiControls.target(player, target -> target instanceof LivingEntity && !(target instanceof Player));
            follower = entity == null ? null : entity.getUUID();
            tell(player, entity == null ? "Light detached." : "Light follows " + entity.getName().getString());
        } else if (item == Items.PISTON && rank >= 2 && platform != null && platform.valid(player, 2)) {
            var look = player.getLookAngle();
            var next = platform.pos.relative(Direction.getNearest(look.x, look.y, look.z));
            platform = move(player, platform, next, 2, false);
        } else if (item == Items.LEAD && rank >= 3 && platform != null && light != null && platform.valid(player, 3) && light.valid(player, 3)) {
            lift = !lift;
            tell(player, lift ? "Lift linked. Stand on the platform to ride." : "Lift unlinked.");
        } else tell(player, "Conjure the light or platform first.");
    }

    void tick(ServerPlayer player) {
        if (follower == null && !lift) return;
        if (light == null || !light.valid(player, 1)) {
            follower = null;
            lift = false;
            return;
        }
        if (follower != null) {
            var target = player.serverLevel().getEntity(follower);
            if (target == null || !target.isAlive() || target.distanceToSqr(player) > 1024) {
                follower = null;
                lift = false;
                return;
            }
            var above = BlockPos.containing(target.getX(), target.getBoundingBox().maxY + 0.5, target.getZ());
            light = move(player, light, above, 1, false);
        }
        if (!lift) return;
        if (platform == null || !platform.valid(player, 3)) {
            lift = false;
            return;
        }
        var delta = light.pos.below(3).subtract(platform.pos);
        if (delta.equals(BlockPos.ZERO)) return;
        var next = platform.pos.relative(Direction.getNearest(delta.getX(), delta.getY(), delta.getZ()));
        platform = move(player, platform, next, 3, player.blockPosition().below().equals(platform.pos) && !player.isPassenger());
    }

    private static Shape move(ServerPlayer player, Shape source, BlockPos dest, int rank, boolean ride) {
        var level = player.serverLevel();
        if (source.pos.equals(dest) || !source.valid(player, rank) || !PsionicAdaptations.permits(player, CONSTRUCT, rank, dest, true)
                || !level.isEmptyBlock(dest) || level.captureBlockSnapshots || level.restoringBlockSnapshots) return source;
        var state = level.getBlockState(source.pos);
        if (!(state.getBlock() instanceof BlockConjured) || !state.getFluidState().isEmpty()
                || level.getBlockTicks().hasScheduledTick(dest, state.getBlock())) return source;
        var delta = Vec3.atLowerCornerOf(dest.subtract(source.pos));
        if (state.getValue(BlockConjured.SOLID) && !level.getEntities(ride ? player : null, new AABB(dest), entity -> !entity.isSpectator()).isEmpty()) return source;
        if (ride && (!PsionicAdaptations.permits(player, CONSTRUCT, rank, dest.above(2), true)
                || !level.noCollision(player, player.getBoundingBox().move(delta)))) return source;
        if (MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, source.pos, state, player)) || !source.valid(player, rank)
                || !level.isEmptyBlock(dest)) return source;
        var snapshot = BlockSnapshot.create(level.dimension(), level, dest);
        var fresh = state.getBlock().defaultBlockState().setValue(BlockConjured.SOLID, state.getValue(BlockConjured.SOLID))
                .setValue(BlockConjured.LIGHT, state.getValue(BlockConjured.LIGHT));
        if (!level.setBlock(dest, fresh, 2)) return source;
        boolean moved = false;
        try {
            if (!(level.getBlockEntity(dest) instanceof TileConjured placed) || ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP)
                    || level.getBlockEntity(dest) != placed || !source.valid(player, rank)) return source;
            placed.colorizer = source.tile.get().colorizer.copy();
            if (!level.removeBlock(source.pos, false)) return source;
            moved = true;
            placed.setChanged();
            level.sendBlockUpdated(dest, fresh, fresh, 3);
            if (source.expires != Long.MAX_VALUE) level.scheduleTick(dest, fresh.getBlock(), (int) (source.expires - level.getGameTime()));
            if (ride) player.teleportTo(player.getX() + delta.x, player.getY() + delta.y, player.getZ() + delta.z);
            return new Shape(dest.immutable(), new WeakReference<>(placed), source.expires);
        } finally {
            if (!moved && level.getBlockState(dest).is(fresh.getBlock())) snapshot.restore(true, false);
        }
    }
}
