package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import com.enderio.enderio.api.conduits.Conduit;
import com.enderio.enderio.api.conduits.bundle.ConduitBundle;
import com.enderio.enderio.api.conduits.connection.ConnectionStatus;
import com.enderio.enderio.api.conduits.network.node.ConduitNode;
import com.enderio.enderio.content.conduits.bundle.ConduitBundleBlockEntity;
import com.enderio.enderio.content.conduits.type.energy.EnergyConduit;
import com.enderio.enderio.content.conduits.type.item.ItemConduit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

record BundleRoute(Port source, Port destination, Step path) {
    record Port(ConduitBundleBlockEntity bundle, Holder<Conduit<?, ?>> conduit, Direction side, BlockEntity target) {
        ConduitNode node() {
            return ((ConduitBundle) bundle).getConduitNode(conduit);
        }

        <Value> Value handler(Capability<Value> capability) {
            return target.getCapability(capability, side.getOpposite()).orElse(null);
        }
    }

    record Step(ConduitBundleBlockEntity bundle, Holder<Conduit<?, ?>> conduit, Step previous) {}

    private static Step step(ServerPlayer player, Perk perk, BlockPos pos, Direction back, Step previous) {
        if (!EnderAdaptations.access(player, perk, pos)
                || !(player.level().getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle)) return null;
        for (var conduit : bundle.getConduits()) {
            if (perk == Perk.DRAFT ? !(conduit.value() instanceof EnergyConduit) : !(conduit.value() instanceof ItemConduit)) continue;
            if (bundle.getConnectionStatus(conduit, back) != (previous == null
                    ? ConnectionStatus.CONNECTED_BLOCK : ConnectionStatus.CONNECTED_CONDUIT)) continue;
            var node = ((ConduitBundle) bundle).getConduitNode(conduit);
            if (node != null && node.isLoaded()) return new Step(bundle, conduit, previous);
        }
        return null;
    }

    static List<BundleRoute> from(ServerPlayer player, BlockEntity origin, Perk perk) {
        var found = new ArrayList<BundleRoute>();
        int budget = 128;
        for (var face : Direction.values()) {
            var first = step(player, perk, origin.getBlockPos().relative(face), face.getOpposite(), null);
            if (first == null) continue;
            var source = new Port(first.bundle, first.conduit, face.getOpposite(), origin);
            var queue = new ArrayDeque<Step>();
            var visited = new HashSet<BlockPos>();
            visited.add(first.bundle.getBlockPos());
            queue.add(first);
            while (!queue.isEmpty() && budget-- > 0 && found.size() < 64) {
                var current = queue.remove();
                for (var side : Direction.values()) {
                    var next = current.bundle.getBlockPos().relative(side);
                    var status = current.bundle.getConnectionStatus(current.conduit, side);
                    if (status == ConnectionStatus.CONNECTED_CONDUIT && visited.add(next)) {
                        var child = step(player, perk, next, side.getOpposite(), current);
                        if (child != null) queue.add(child);
                    } else if (status == ConnectionStatus.CONNECTED_BLOCK && !next.equals(origin.getBlockPos())
                            && EnderAdaptations.access(player, perk, next)) {
                        var target = player.level().getBlockEntity(next);
                        if (target != null && !target.isRemoved()) found.add(new BundleRoute(source,
                                new Port(current.bundle, current.conduit, side, target), current));
                    }
                }
            }
        }
        return found;
    }
}
