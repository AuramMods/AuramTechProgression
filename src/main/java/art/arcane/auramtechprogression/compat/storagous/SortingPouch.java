package art.arcane.auramtechprogression.compat.storagous;

import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.network.security.Permission;
import com.refinedmods.refinedstorage.apiimpl.network.node.ImporterNetworkNode;
import com.refinedmods.refinedstorage.blockentity.config.IWhitelistBlacklist;
import com.refinedmods.refinedstorage.util.LevelUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemHandlerHelper;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.Perk.BUS;

final class SortingPouch {
    private static final class Route {
        final WeakReference<ImporterNetworkNode> endpoint;
        final ItemStack sample;
        int tagged;
        int baseline;

        Route(ServerPlayer player, ImporterNetworkNode importer, ItemStack sample) {
            endpoint = new WeakReference<>(importer);
            this.sample = sample.copyWithCount(1);
            baseline = count(player, sample);
        }

        void clamp(ServerPlayer player) {
            int held = count(player, sample);
            tagged = Math.min(tagged, Math.max(0, held - baseline));
            baseline = held - tagged;
        }
    }

    private final List<Route> routes = new ArrayList<>();

    static int count(ServerPlayer player, ItemStack sample) {
        int total = 0;
        for (var stack : player.getInventory().items) if (ItemStack.isSameItemSameTags(stack, sample)) total += stack.getCount();
        return total;
    }

    static int send(ServerPlayer player, ItemStack sample, int quantity, Function<ItemStack, Integer> transfer) {
        int moved = 0;
        var inventory = player.getInventory();
        for (int index = inventory.items.size() - 1; index >= 0 && moved < quantity; index--) {
            var stack = inventory.items.get(index);
            if (!ItemStack.isSameItemSameTags(stack, sample)) continue;
            int accepted = transfer.apply(stack.copyWithCount(Math.min(quantity - moved, stack.getCount())));
            if (accepted <= 0) break;
            inventory.removeItem(index, accepted);
            moved += accepted;
        }
        return moved;
    }

    void link(ServerPlayer player, ImporterNetworkNode importer, ItemStack sample) {
        if (sample.isEmpty()) return;
        if (routes.removeIf(route -> ItemStack.isSameItemSameTags(route.sample, sample))) {
            FieldKit.tell(player, "Route removed.");
            return;
        }
        if (routes.size() >= (StoragousAdaptations.rank(player, BUS) >= 2 ? 8 : 1)) {
            FieldKit.tell(player, "Unlink a sample first.");
            return;
        }
        routes.add(new Route(player, importer, sample));
        FieldKit.tell(player, "New pickups of " + sample.getHoverName().getString() + " tagged for " + importer.getPos().toShortString());
    }

    boolean collect(ServerPlayer player, ItemStack sample) {
        int rank = StoragousAdaptations.rank(player, BUS);
        if (rank == 0) return false;
        for (int index = 0; index < routes.size() && (index == 0 || rank >= 2); index++) {
            var route = routes.get(index);
            if (ItemStack.isSameItemSameTags(route.sample, sample)) {
                int held = count(player, sample);
                int before = Math.max(0, held - sample.getCount());
                route.tagged = Math.min(route.tagged, Math.max(0, before - route.baseline)) + held - before;
                route.baseline = held - route.tagged;
                return true;
            }
        }
        return false;
    }

    void reconcile(ServerPlayer player) {
        routes.removeIf(route -> route.endpoint.get() == null);
        for (var route : routes) route.clamp(player);
    }

    void dock(ServerPlayer player, INetwork network, ItemStack grid) {
        if (!FieldKit.access(player, network, Permission.INSERT)) return;
        int rank = StoragousAdaptations.rank(player, BUS);
        if (rank == 0 || !grid.isEmpty() && (rank < 3 || !Wireless.inRange(player, network, grid))) return;
        reconcile(player);
        for (int index = 0; index < routes.size() && (index == 0 || rank >= 2); index++) {
            var route = routes.get(index);
            var bus = route.endpoint.get();
            if (bus == null || route.tagged == 0 || bus.getNetwork() != network || !bus.isActive() || bus.getType() != 0
                    || FieldKit.node(player, bus.getPos()) != bus || !FieldKit.permitted(player, bus.getPos().relative(bus.getDirection()), false)
                    || !IWhitelistBlacklist.acceptsItem(bus.getItemFilters(), bus.getWhitelistBlacklistMode(), bus.getCompare(), route.sample)) continue;
            var input = LevelUtils.getItemHandler(bus.getFacingBlockEntity(), bus.getDirection().getOpposite());
            if (input == null) continue;
            int moved = send(player, route.sample, route.tagged, stack -> Wireless.insert(grid, stack,
                    cargo -> ItemHandlerHelper.insertItemStacked(input, cargo, false)));
            route.tagged -= moved;
            if (moved > 0) FieldKit.tell(player, "Docked " + moved + " × " + route.sample.getHoverName().getString());
        }
    }
}
