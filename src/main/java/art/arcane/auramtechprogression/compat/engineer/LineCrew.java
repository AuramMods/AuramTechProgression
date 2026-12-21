package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations.Perk;
import blusunrize.immersiveengineering.api.TargetingInfo;
import blusunrize.immersiveengineering.api.wires.Connection;
import blusunrize.immersiveengineering.api.wires.ConnectionPoint;
import blusunrize.immersiveengineering.api.wires.GlobalWireNetwork;
import blusunrize.immersiveengineering.api.wires.IImmersiveConnectable;
import blusunrize.immersiveengineering.api.wires.utils.WireUtils;
import blusunrize.immersiveengineering.api.wires.utils.WirecoilUtils;
import blusunrize.immersiveengineering.common.items.WireCoilItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class LineCrew {
    private record End(BlockEntity block, ConnectionPoint point, Direction face) {
        boolean loaded(ServerPlayer player) {
            return !block.isRemoved() && block.getLevel() == player.level() && EngineerAdaptations.access(player, Perk.WIRE, point.position());
        }

        void attach(ServerPlayer player, WireCoilItem coil) {
            var pos = point.position();
            WireCoilItem.doCoilUse(coil, player, player.level(), pos, InteractionHand.MAIN_HAND, face,
                    pos.getX() + .5f, pos.getY() + .5f, pos.getZ() + .5f);
        }
    }

    private record Cart(ItemEntity crate, Connection wire, ConnectionPoint start, long time) {}
    private static final Map<ServerPlayer, List<End>> routes = new WeakHashMap<>();
    private static final Map<ServerPlayer, Cart> carts = new WeakHashMap<>();

    static boolean tap(ServerPlayer player, BlockPos pos, Direction face) {
        var held = player.getMainHandItem();
        boolean crate = FieldKit.is(held, "crate") || FieldKit.is(held, "reinforced_crate");
        if (!crate && !(held.getItem() instanceof WireCoilItem)) return false;
        int rank = FieldKit.rank(player, Perk.WIRE, pos);
        if (rank == 0) return false;
        if (crate) return rank == 3 && send(player, pos);
        if (WirecoilUtils.hasWireLink(held)) return FieldKit.say(player, "Finish your single wire first.");
        var coil = (WireCoilItem) held.getItem();
        var block = player.level().getBlockEntity(pos);
        var relay = (IImmersiveConnectable) block;
        var target = new TargetingInfo(face, .5f, .5f, .5f);
        if (!relay.canConnect() || !relay.getConnectionMaster(coil.getWireType(held), target).equals(pos)) return false;
        var point = relay.getTargetedPoint(target, BlockPos.ZERO);
        if (point == null) return false;
        var next = new End(block, point, face);
        var route = routes.computeIfAbsent(player, ignored -> new ArrayList<>());
        if (route.stream().anyMatch(end -> !end.loaded(player))) route.clear();
        int reach = coil.getMaxLength(held);
        if (route.isEmpty()) {
            route.add(next);
            return FieldKit.say(player, "First relay marked. This coil spans " + reach + " blocks.");
        }
        var last = route.get(route.size() - 1);
        if (last.point.equals(point)) {
            routes.remove(player);
            if (route.size() < 2 || rank < 2) return FieldKit.say(player, "Survey cleared.");
            if (held.getCount() < route.size() - 1) return FieldKit.say(player, "Bring one coil for each span.");
            for (int index = 1; index < route.size(); index++) {
                var start = route.get(index - 1);
                var finish = route.get(index);
                if (span(player, coil, start, finish, false) == null) return FieldKit.say(player, "Pull stopped at span " + index + ".");
                try {
                    start.attach(player, coil);
                    if (WirecoilUtils.hasWireLink(held)) finish.attach(player, coil);
                } finally {
                    WirecoilUtils.clearWireLink(held);
                }
                if (!connected(player, start.point, finish.point)) return FieldKit.say(player, "Relay refused span " + index + ".");
            }
            return FieldKit.say(player, "Connected " + (route.size() - 1) + " spans.");
        }
        if (route.size() >= 9) return FieldKit.say(player, "Tap the last relay again to pull eight spans.");
        var wire = span(player, coil, last, next, true);
        if (wire == null) return true;
        if (rank == 1) routes.remove(player);
        else route.add(next);
        var middle = wire.getPoint(.5, last.point);
        double sag = (wire.getPoint(0, last.point).y + wire.getPoint(1, last.point).y) / 2 - middle.y;
        return FieldKit.say(player, "Clear. Sag: " + Math.round(sag * 100) + " cm. Limit: " + reach + " blocks."
                + (rank >= 2 ? " Tap again to pull." : ""));
    }

    private static boolean connected(ServerPlayer player, ConnectionPoint from, ConnectionPoint to) {
        var links = GlobalWireNetwork.getNetwork(player.level()).getLocalNet(from).getConnections(from);
        return links != null && links.stream().anyMatch(link -> !link.isInternal() && link.getOtherEnd(from).equals(to));
    }

    private static Connection span(ServerPlayer player, WireCoilItem coil, End from, End to, boolean preview) {
        var held = player.getMainHandItem();
        var wire = coil.getWireType(held);
        var first = (IImmersiveConnectable) from.block;
        var second = (IImmersiveConnectable) to.block;
        int limit = coil.getMaxLength(held);
        if (!from.loaded(player) || !to.loaded(player) || from.point.position().distSqr(to.point.position()) > (long) limit * limit
                || !first.canConnectCable(wire, from.point, BlockPos.ZERO) || !second.canConnectCable(wire, to.point, BlockPos.ZERO)
                || connected(player, from.point, to.point)) {
            FieldKit.say(player, "Check the relay type, free connections and " + limit + " block limit.");
            return null;
        }
        var line = new Connection(wire, from.point, to.point, GlobalWireNetwork.getNetwork(player.level()));
        var ignored = new HashSet<>(first.getIgnored(second));
        ignored.addAll(second.getIgnored(first));
        var path = new HashSet<BlockPos>();
        WireUtils.raytraceAlongCatenary(line, hit -> path.add(hit.block()), hit -> {});
        for (var pos : path) if (!EngineerAdaptations.access(player, Perk.WIRE, pos)) {
            FieldKit.say(player, "The span crosses protected or unloaded ground.");
            return null;
        }
        var blocked = WireUtils.findObstructingBlocks(player.level(), line, ignored);
        if (preview) for (int step = 0; step <= 32; step++) {
            var location = Vec3.atLowerCornerOf(from.point.position()).add(line.getPoint(step / 32.0, from.point));
            FieldKit.point(player, blocked.isEmpty() ? ParticleTypes.END_ROD : ParticleTypes.FLAME, location);
        }
        if (blocked.isEmpty()) return line;
        FieldKit.say(player, "Blocked at " + blocked.iterator().next().toShortString() + ".");
        return null;
    }

    private static boolean send(ServerPlayer player, BlockPos pos) {
        if (carts.containsKey(player)) return FieldKit.say(player, "Your trolley is still moving.");
        var links = GlobalWireNetwork.getNetwork(player.level()).getLocalNet(pos).getConnections(pos);
        if (links == null) return false;
        var wire = links.stream().filter(link -> !link.isInternal()).max(java.util.Comparator.comparingDouble(link -> {
            var start = link.getEndFor(pos);
            return Vec3.atLowerCornerOf(link.getOtherEnd(start).position().subtract(pos)).normalize().dot(player.getLookAngle());
        })).orElse(null);
        if (wire == null) return false;
        var start = wire.getEndFor(pos);
        if (!EngineerAdaptations.access(player, Perk.WIRE, wire.getOtherEnd(start).position())) return false;
        var location = Vec3.atCenterOf(pos).add(0, .7, 0);
        var held = player.getMainHandItem();
        var item = new ItemEntity(player.level(), location.x, location.y, location.z, held.copyWithCount(1), 0, 0, 0);
        item.setPickUpDelay(42);
        if (!player.level().addFreshEntity(item)) return false;
        held.shrink(1);
        carts.put(player, new Cart(item, wire, start, player.level().getGameTime()));
        return FieldKit.say(player, "Crate on the wire.");
    }

    static void tick(ServerPlayer player) {
        var cart = carts.get(player);
        if (cart == null) return;
        long elapsed = player.level().getGameTime() - cart.time;
        var location = Vec3.atLowerCornerOf(cart.start.position()).add(cart.wire.getPoint(Math.min(1, elapsed / 40.0), cart.start)).add(0, -.35, 0);
        if (cart.crate.isRemoved() || cart.crate.level() != player.level() || FieldKit.rank(player, Perk.WIRE, BlockPos.containing(location)) < 3
                || !player.level().hasChunkAt(cart.start.position()) || !player.level().hasChunkAt(cart.wire.getOtherEnd(cart.start).position())
                || !connected(player, cart.start, cart.wire.getOtherEnd(cart.start))) {
            carts.remove(player);
            return;
        }
        cart.crate.setDeltaMovement(Vec3.ZERO);
        cart.crate.teleportTo(location.x, location.y, location.z);
        FieldKit.point(player, ParticleTypes.CRIT, location.add(0, .35, 0));
        if (elapsed >= 40) carts.remove(player);
    }

    static void clear(ServerPlayer player) {
        routes.remove(player);
        carts.remove(player);
    }
}
