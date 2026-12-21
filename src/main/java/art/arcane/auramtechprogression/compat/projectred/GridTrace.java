package art.arcane.auramtechprogression.compat.projectred;

import codechicken.lib.vec.Rotation;
import mrtjp.projectred.api.IBundledEmitter;
import mrtjp.projectred.api.IBundledTile;
import mrtjp.projectred.core.FaceLookup;
import mrtjp.projectred.core.part.IConnectableFacePart;
import mrtjp.projectred.transmission.part.IBundledCablePart;
import mrtjp.projectred.transmission.part.IInsulatedRedwirePart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations.Perk.SURVEY;
import static art.arcane.auramtechprogression.compat.projectred.ElectricianControls.tell;

final class GridTrace {
    private static final Map<UUID, GridTrace> WATCH = new HashMap<>();
    private static final int LIMIT = 64;
    private final List<Node> path = new ArrayList<>();
    private final DyeColor color;
    private final long deadline;
    private long first = -1;

    private static final class Node {
        final IConnectableFacePart wire;
        final Node parent;
        final int connections;
        int strength;
        long arrival = -1;

        Node(IConnectableFacePart wire, Node parent, int color) {
            this.wire = wire;
            this.parent = parent;
            this.connections = wire.getConnMap();
            this.strength = sample(color);
        }

        int sample(int color) {
            if (wire instanceof IBundledCablePart cable) return cable.getBundledSignal()[color] & 255;
            return ((IInsulatedRedwirePart) wire).getRedwireSignal(0) & 255;
        }
    }

    private GridTrace(DyeColor color, long now) {
        this.color = color;
        deadline = now + 200;
    }

    static void probe(ServerPlayer player, IConnectableFacePart start, DyeColor color, boolean watch) {
        if (!(start instanceof IBundledCablePart)) return;
        var trace = new GridTrace(color, player.level().getGameTime());
        WATCH.remove(player.getUUID());
        trace.follow(player, start);
        if (watch) {
            WATCH.put(player.getUUID(), trace);
            tell(player, "Watching the next rising edge for 10 seconds.");
        }
    }

    private void follow(ServerPlayer player, IConnectableFacePart start) {
        var seen = new IdentityHashMap<IConnectableFacePart, Node>();
        int channel = color.getId();
        var peak = new Node(start, null, channel);
        path.add(peak);
        seen.put(start, peak);
        BlockPos source = null;
        int strongest = peak.strength;
        for (int index = 0; index < path.size(); index++) {
            Node node = path.get(index);
            var wire = node.wire;
            for (int port = 0; port < 4; port++) {
                if (!wire.maskConnects(port)) continue;
                boolean corner = wire.maskConnectsCorner(port);
                boolean straight = wire.maskConnectsStraight(port);
                BlockPos pos = corner ? wire.posOfCorner(port) : straight ? wire.posOfStraight(port) : wire.pos();
                if (!pos.closerToCenterThan(player.position(), 32) || ElectricianAdaptations.at(player, SURVEY, pos) < 2) continue;
                var next = corner ? FaceLookup.lookupCorner(wire.level(), wire.pos(), wire.getSide(), port)
                        : straight ? FaceLookup.lookupStraight(wire.level(), wire.pos(), wire.getSide(), port)
                        : FaceLookup.lookupInsideFace(wire.level(), wire.pos(), wire.getSide(), port);
                if (next.part instanceof IConnectableFacePart neighbor && (neighbor instanceof IBundledCablePart
                        || neighbor instanceof IInsulatedRedwirePart insulated && insulated.getInsulatedColour() == channel)) {
                    if (path.size() >= LIMIT || seen.containsKey(neighbor)) continue;
                    var branch = new Node(neighbor, node, channel);
                    seen.put(neighbor, branch);
                    path.add(branch);
                    if (branch.strength > strongest) {
                        peak = branch;
                        strongest = branch.strength;
                        source = null;
                    }
                } else {
                    byte[] signals = next.part instanceof IBundledEmitter emitter ? emitter.getBundledSignal(next.otherRotation)
                            : next.tile instanceof IBundledTile tile ? tile.getBundledSignal(Rotation.rotateSide(next.otherSide, next.otherRotation)) : null;
                    if (signals != null && signals.length > channel && (signals[channel] & 255) >= strongest) {
                        source = pos;
                        strongest = signals[channel] & 255;
                        peak = node;
                    }
                }
            }
        }
        String message = strongest == 0 ? "no live source" : source == null ? "peak " + strongest + " at " + peak.wire.pos().toShortString()
                : "source " + source.toShortString() + " at " + strongest;
        tell(player, color.getName() + ": " + message + " (" + path.size() + "/64 wires)");
        if (strongest > 0) for (Node node = peak; node != null; node = node.parent) mark(player, node.wire.pos(), false);
    }

    private static void mark(ServerPlayer player, BlockPos pos, boolean late) {
        player.serverLevel().sendParticles(player, late ? ParticleTypes.FLAME : ParticleTypes.ELECTRIC_SPARK,
                false, pos.getX() + .5, pos.getY() + .25, pos.getZ() + .5, 5, .15, .05, .15, .01);
    }

    static void tick(MinecraftServer server) {
        WATCH.entrySet().removeIf(entry -> {
            var player = server.getPlayerList().getPlayer(entry.getKey());
            return player == null || entry.getValue().sample(player);
        });
    }

    private boolean sample(ServerPlayer player) {
        long now = player.level().getGameTime();
        Node early = null;
        Node late = null;
        int missing = 0;
        for (Node node : path) {
            if (!ElectricianControls.nearby(player, node.wire, SURVEY, 3) || node.wire.getConnMap() != node.connections) return true;
            int current = node.sample(color.getId());
            if (current > node.strength && node.arrival < 0) {
                if (first < 0) first = now;
                node.arrival = now;
            }
            node.strength = current;
            if (node.arrival < 0) missing++;
            else {
                if (early == null || node.arrival < early.arrival) early = node;
                if (late == null || node.arrival > late.arrival) late = node;
            }
        }
        if (now < deadline && (first < 0 || missing > 0 && now < first + 20)) return false;
        if (early == null) tell(player, "No rising edge detected.");
        else {
            tell(player, color.getName() + " first at " + early.wire.pos().toShortString() + ", last at " + late.wire.pos().toShortString()
                    + " (+" + (late.arrival - first) + " ticks). Unreached: " + missing);
            for (Node node : path) if (node.arrival >= 0) mark(player, node.wire.pos(), node.arrival > first);
        }
        return true;
    }
}
