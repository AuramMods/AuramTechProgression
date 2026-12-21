package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk.TRAIN;
import static art.arcane.auramtechprogression.compat.create.progression.Railhead.tell;

public final class FlagStop {
    private static final String KEY = "auram.flagStop";
    private static final Map<Train, Call> CALLS = new WeakHashMap<>();

    private record Call(UUID stop, int rank, long depart) {}
    private record Route(Train train, DiscoveredPath path) {}

    private FlagStop() {}

    static void use(ServerPlayer owner, StationBlockEntity tile, int rank) {
        GlobalStation platform = tile.getStation();
        int request = owner.getMainHandItem().is(Items.COMPASS) ? 3 : owner.getMainHandItem().is(Items.GREEN_DYE) ? 2 : 1;
        if (rank < request || platform == null || platform.assembling) {
            tell(owner, "Use a connected station and learn Flag Stop " + "I".repeat(request) + ".");
            return;
        }
        Route best = null;
        int checked = 0;
        int paths = 0;
        for (var train : Create.RAILWAYS.trains.values()) {
            if (++checked > 512 || paths >= 16) break;
            if (!owner.getUUID().equals(train.owner) || train.graph == null || train.invalid || train.derailed
                    || active(train) || RailheadRecall.active(train) || !RailheadRecall.unoccupied(train)) continue;
            if (request == 1) {
                if (train.speed == 0 || !train.navigation.isActive() || train.runtime.getSchedule() == null || train.runtime.paused
                        || train.navigation.destination == platform) continue;
            } else {
                GlobalStation source = train.getCurrentStation();
                if (source == null || source == platform || source.getPresentTrain() != train || !accessible(owner, source)
                        || train.speed != 0 || train.navigation.isActive() || train.runtime.getSchedule() != null && !train.runtime.paused) continue;
            }
            if (!accessibleCars(owner, train)) continue;
            paths++;
            GlobalStation stop = request == 3 ? lastStop(train.graph, platform) : platform;
            if (stop == null || train.graph.getPoint(EdgePointType.STATION, stop.id) != stop || !accessible(owner, stop)
                    || stop.getImminentTrain() != null && stop.getImminentTrain() != train) continue;
            DiscoveredPath path = train.navigation.findPathTo(stop, 256);
            if (path == null || Math.abs(path.distance) > 256 || !RailheadRecall.conductor(train, path.distance < 0)) continue;
            if (request == 1) {
                if (train.speed * path.distance <= 0 || Math.abs(path.distance) >= train.navigation.distanceToDestination
                        || Math.abs(path.distance) < train.speed * train.speed / (2 * train.acceleration())
                        || train.navigation.findNearestApproachable(train.speed > 0) != platform) continue;
            }
            if (best == null || Math.abs(path.distance) < Math.abs(best.path.distance)) best = new Route(train, path);
        }
        if (best == null) {
            tell(owner, "No suitable train. Check ownership, conductor, passengers, route and platform access.");
            return;
        }
        Train train = best.train;
        CALLS.put(train, new Call(best.path.destination.id, request, 0));
        if (request == 3 && train.fuelTicks <= 0) {
            train.burnFuel();
            if (train.fuelTicks <= 0) {
                CALLS.remove(train);
                tell(owner, "Supply fuel in your rescue train's burner inventory.");
                return;
            }
        }
        if (request == 1) train.navigation.cancelNavigation();
        if (train.navigation.startNavigation(best.path) < 0) {
            CALLS.remove(train);
            tell(owner, "Train cannot start that route.");
            return;
        }
        tell(owner, train.name.getString() + " will stop at " + best.path.destination.name + ".");
    }

    private static boolean accessible(ServerPlayer owner, GlobalStation station) {
        return !station.assembling && station.getBlockEntityDimension() == owner.level().dimension()
                && Railhead.access(owner, TRAIN, station.getBlockEntityPos(), false)
                && owner.level().getBlockEntity(station.getBlockEntityPos()) instanceof StationBlockEntity tile && tile.getStation() == station;
    }

    private static boolean accessibleCars(ServerPlayer owner, Train train) {
        for (var car : train.carriages) {
            var entity = car.anyAvailableEntity();
            if (entity == null || entity.level() != owner.level() || !Railhead.access(owner, TRAIN, entity.blockPosition(), false)) return false;
        }
        return true;
    }

    private static GlobalStation lastStop(TrackGraph graph, GlobalStation platform) {
        if (graph.getPoint(EdgePointType.STATION, platform.id) != null || graph.getNodes().size() > 4096) return null;
        TrackGraph remote = Create.RAILWAYS.trackNetworks.values().stream().limit(512)
                .filter(network -> network.getPoint(EdgePointType.STATION, platform.id) == platform).findFirst().orElse(null);
        if (remote == null || remote.getNodes().size() > 4096) return null;
        var ends = ends(remote, platform);
        TrackEdge inward = null;
        double gap = 64;
        for (var near : ends(graph, platform)) {
            for (var far : ends) {
                var offset = far.node1.getLocation().getLocation().subtract(near.node1.getLocation().getLocation());
                if (offset.length() >= gap || near.getDirection(true).dot(offset.normalize()) > -.95
                        || far.getDirection(true).dot(offset.normalize()) < .95) continue;
                inward = near;
                gap = offset.length();
            }
        }
        for (int count = 0; inward != null && count < 64; count++) {
            GlobalStation closest = null;
            for (var stop : graph.getPoints(EdgePointType.STATION)) {
                if (!stop.edgeLocation.either(inward.node1.getLocation()::equals) || !stop.edgeLocation.either(inward.node2.getLocation()::equals)) continue;
                if (closest == null || stop.getLocationOn(inward) < closest.getLocationOn(inward)) closest = stop;
            }
            if (closest != null) return closest;
            var next = graph.getConnectionsFrom(inward.node2);
            if (next.size() != 2) return null;
            for (var edge : next.values()) if (edge.node2 != inward.node1) {
                inward = edge;
                break;
            }
        }
        return null;
    }

    private static java.util.List<TrackEdge> ends(TrackGraph graph, GlobalStation platform) {
        return graph.getNodes().stream().filter(node -> node.dimension == platform.getBlockEntityDimension())
                .map(graph::locateNode).map(graph::getConnectionsFrom).filter(edges -> edges.size() == 1)
                .map(edges -> edges.values().iterator().next()).filter(edge -> !edge.isInterDimensional()).limit(64).toList();
    }

    public static boolean active(Train train) {
        return CALLS.containsKey(train);
    }

    public static boolean holdSchedule(Train train, MinecraftServer server) {
        var call = CALLS.get(train);
        if (call == null) return false;
        var destination = train.navigation.destination;
        var owner = CreationistProgress.owner(server, train.owner);
        if (destination == null || !call.stop.equals(destination.id)) {
            if (destination == null && call.rank == 1 && call.stop.equals(train.currentStation) && !train.manualTick
                    && CreationistAdaptations.rank(owner, TRAIN) > 0) {
                long now = owner.level().getGameTime();
                if (call.depart == 0) CALLS.put(train, new Call(call.stop, 1, now + 200));
                if (call.depart == 0 || call.depart > now) return true;
            }
            CALLS.remove(train);
            return false;
        }
        if (CreationistAdaptations.rank(owner, TRAIN) < call.rank || train.invalid || train.derailed
                || !accessible(owner, destination) || !RailheadRecall.unoccupied(train) || !accessibleCars(owner, train)
                || !RailheadRecall.conductor(train, train.navigation.destinationBehindTrain)
                || call.rank >= 2 && train.runtime.getSchedule() != null && !train.runtime.paused) {
            CALLS.remove(train);
            train.navigation.cancelNavigation();
            RailheadTrack.stop(train);
        }
        return true;
    }

    public static void save(Train train, CompoundTag tag) {
        Call call = CALLS.get(train);
        if (call == null) return;
        var data = new CompoundTag();
        data.putUUID("Stop", call.stop);
        data.putInt("Rank", call.rank);
        data.putLong("Depart", call.depart);
        tag.put(KEY, data);
    }

    public static void load(Train train, CompoundTag tag) {
        if (!tag.contains(KEY)) return;
        var data = tag.getCompound(KEY);
        if (data.hasUUID("Stop")) CALLS.put(train, new Call(data.getUUID("Stop"), data.getInt("Rank"), data.getLong("Depart")));
    }
}
