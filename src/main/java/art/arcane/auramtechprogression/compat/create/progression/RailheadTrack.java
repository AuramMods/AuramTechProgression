package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.List;

public final class RailheadTrack {
    private RailheadTrack() {}

    public static void advance(Train train, MinecraftServer server) {
        if (!train.manualTick || train.speed <= 0 || train.navigation.isActive() || train.derailed || train.invalid
                || train.carriages.isEmpty() || train.owner == null) return;
        Carriage lead = train.carriages.get(0);
        var entity = lead.anyAvailableEntity();
        if (entity == null || !entity.getControllingPlayer().filter(train.owner::equals).isPresent()) return;
        ServerPlayer driver = CreationistProgress.owner(server, train.owner);
        if (driver == null || !(driver.getOffhandItem().getItem() instanceof TrackBlockItem)
                || CreationistAdaptations.railheadRank(driver) < 3) return;
        train.speed = Math.min(train.speed, 0.5);
        if (train.carriageWaitingForChunks != -1 || lead.storage == null || lead.presentInMultipleDimensions()
                || lead.stalled || !entity.isAlive() || entity.level() != driver.level()
                || !Railhead.access(driver, entity.blockPosition(), false) || !extend(driver, lead)) {
            stop(train);
            if (driver.tickCount % 20 == 0) Railhead.tell(driver, "Railhead stopped. Check track stock, clearance and build access.");
        }
    }

    static void stop(Train train) {
        train.speed = 0;
        train.targetSpeed = 0;
        train.speedBeforeStall = null;
    }

    static boolean extend(ServerPlayer driver, Carriage lead) {
        var point = lead.getLeadingPoint();
        var edge = point.edge;
        ServerLevel level = driver.serverLevel();
        if (edge == null || edge.isTurn() || edge.isInterDimensional() || point.upsideDown
                || edge.node2.getLocation().dimension != level.dimension() || edge.getLength() <= 0) return false;
        Vec3 axis = edge.getDirection(true);
        Direction forward = Direction.getNearest(axis.x, axis.y, axis.z);
        if (!forward.getAxis().isHorizontal() || axis.dot(Vec3.atLowerCornerOf(forward.getNormal())) < 0.99999) return false;
        BlockPos wheel = BlockPos.containing(edge.getPosition(null, point.position / edge.getLength()));
        if (!wheel.closerToCenterThan(driver.position(), 32)) return false;
        TrackShape shape = forward.getAxis() == Direction.Axis.X ? TrackShape.XO : TrackShape.ZO;
        TrackBlock track = edge.getTrackMaterial().getBlock();
        for (int offset = 0; offset <= 4; offset++) {
            BlockPos pos = wheel.relative(forward, offset);
            if (!level.hasChunkAt(pos)) return false;
            BlockState existing = level.getBlockState(pos);
            if (existing.is(track) && existing.getValue(TrackBlock.SHAPE) == shape && !existing.getValue(TrackBlock.HAS_BE)) continue;
            if (offset == 0 || !existing.isAir() || !level.hasChunksAt(pos.offset(-2, -1, -2), pos.offset(2, 3, 2))
                    || !level.isEmptyBlock(pos.above()) || !level.isEmptyBlock(pos.above(2))
                    || !level.isEmptyBlock(pos.relative(forward))
                    || !Railhead.access(driver, pos, true) || !driver.mayUseItemAt(pos, forward, driver.getOffhandItem())) return false;
            BlockState placed = track.defaultBlockState().setValue(TrackBlock.SHAPE, shape);
            if (!placed.canSurvive(level, pos) || !level.isUnobstructed(placed, pos, net.minecraft.world.phys.shapes.CollisionContext.empty())) return false;
            var requirement = new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, track.asItem());
            var plan = RailheadCargo.plan(List.of(lead.storage.getMountedItems()), requirement.getRequiredItems());
            return plan != null && place(driver, pos, forward, placed, plan);
        }
        return true;
    }

    private static boolean place(ServerPlayer driver, BlockPos pos, Direction forward, BlockState track, RailheadCargo plan) {
        ServerLevel level = driver.serverLevel();
        if (level.captureBlockSnapshots || level.restoringBlockSnapshots || !level.capturedBlockSnapshots.isEmpty()) return false;
        level.captureBlockSnapshots = true;
        try {
            if (!level.setBlock(pos, track, Block.UPDATE_ALL)) return false;
        } finally {
            level.captureBlockSnapshots = false;
        }
        var snapshot = level.capturedBlockSnapshots.remove(0);
        if (ForgeEventFactory.onBlockPlace(driver, snapshot, forward) || level.getBlockState(pos) != track || !plan.pay()) {
            level.restoringBlockSnapshots = true;
            try {
                snapshot.restore(true, false);
            } finally {
                level.restoringBlockSnapshots = false;
            }
            return false;
        }
        track.onPlace(level, pos, snapshot.getReplacedBlock(), false);
        level.markAndNotifyBlock(pos, level.getChunkAt(pos), snapshot.getReplacedBlock(), track, snapshot.getFlag(), 512);
        return true;
    }
}
