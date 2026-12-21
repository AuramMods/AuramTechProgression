package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.station.GlobalStation;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public record RailheadRecall(BlockPos cannon, UUID destination) {
    private static final String KEY = "auram.railhead.return";
    private static final Map<Train, RailheadRecall> ACTIVE = new WeakHashMap<>();

    static void call(ServerPlayer owner, SchematicannonBlockEntity cannon, Train train, GlobalStation dock,
                     ItemRequirement requirement) {
        GlobalStation source = train.getCurrentStation();
        if (source == null || source == dock || source.assembling || source.getPresentTrain() != train
                || dock.getImminentTrain() != null || train.speed != 0 || train.navigation.isActive() || !available(train)
                || source.getBlockEntityDimension() != owner.level().dimension()
                || train.graph.getPoint(EdgePointType.STATION, dock.id) != dock
                || !Railhead.access(owner, source.getBlockEntityPos(), false)) return;
        var cargo = Railhead.cargo(owner, train, source.getBlockEntityPos());
        if (RailheadCargo.plan(cargo, requirement.getRequiredItems()) == null) return;
        var path = train.navigation.findPathTo(dock, 256);
        if (path == null || Math.abs(path.distance) > 256 || !conductor(train, path.distance < 0)) return;
        if (train.navigation.startNavigation(path) < 0) return;
        ACTIVE.put(train, new RailheadRecall(cannon.getBlockPos(), dock.id));
        Railhead.tell(owner, "Railhead called " + train.name.getString() + " back to " + dock.name + ".");
    }

    static boolean conductor(Train train, boolean backwards) {
        return backwards ? train.doubleEnded && train.hasBackwardConductor() : train.hasForwardConductor();
    }

    public static boolean active(Train train) {
        return ACTIVE.containsKey(train);
    }

    private static boolean available(Train train) {
        return (train.runtime.getSchedule() == null || train.runtime.paused) && unoccupied(train);
    }

    static boolean unoccupied(Train train) {
        if (train.manualTick || train.carriageWaitingForChunks != -1 || train.countPlayerPassengers() != 0) return false;
        for (var car : train.carriages) {
            var entity = car.anyAvailableEntity();
            if (entity == null || !entity.isAlive() || car.presentInMultipleDimensions() || car.stalled
                    || entity.getControllingPlayer().isPresent() || !entity.level().hasChunkAt(entity.blockPosition())) return false;
        }
        return true;
    }

    public static void check(Train train, MinecraftServer server) {
        RailheadRecall recall = ACTIVE.get(train);
        if (recall == null) return;
        GlobalStation destination = train.navigation.destination;
        if (destination == null || !recall.destination.equals(destination.id)) {
            ACTIVE.remove(train);
            return;
        }
        ServerPlayer owner = CreationistProgress.owner(server, train.owner);
        if (CreationistAdaptations.railheadRank(owner) >= 2 && available(train)
                && conductor(train, train.navigation.destinationBehindTrain)
                && owner.level().dimension() == destination.getBlockEntityDimension()
                && owner.level().hasChunkAt(recall.cannon)
                && owner.level().getBlockEntity(recall.cannon) instanceof SchematicannonBlockEntity cannon
                && CreationistProgress.owner(cannon) == owner && cannon.missingItem != null
                && cannon.state == SchematicannonBlockEntity.State.PAUSED && !cannon.inventory.getStackInSlot(0).isEmpty()
                && Railhead.station(owner, cannon, train) == destination) return;
        ACTIVE.remove(train);
        train.navigation.cancelNavigation();
        RailheadTrack.stop(train);
    }

    public static void save(Train train, CompoundTag tag) {
        RailheadRecall recall = ACTIVE.get(train);
        if (recall == null || train.navigation.destination == null || !recall.destination.equals(train.navigation.destination.id)) return;
        tag.putLong(KEY, recall.cannon.asLong());
    }

    public static void load(Train train, CompoundTag tag) {
        if (tag.contains(KEY) && train.navigation.destination != null) {
            ACTIVE.put(train, new RailheadRecall(BlockPos.of(tag.getLong(KEY)), train.navigation.destination.id));
        }
    }
}
