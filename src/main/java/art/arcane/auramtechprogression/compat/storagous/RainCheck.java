package art.arcane.auramtechprogression.compat.storagous;

import art.arcane.auramtechprogression.mixin.storagous.PreviewAccess;
import com.refinedmods.refinedstorage.api.autocrafting.task.CalculationResultType;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.network.security.Permission;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.preview.FluidCraftingPreviewElement;
import com.refinedmods.refinedstorage.apiimpl.autocrafting.preview.ItemCraftingPreviewElement;
import com.refinedmods.refinedstorage.apiimpl.network.node.GridNetworkNode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static art.arcane.auramtechprogression.compat.storagous.FieldKit.tell;
import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.Perk.CRAFTER;

public final class RainCheck {
    private record Parts(List<ItemStack> items, List<FluidStack> fluids) {
        boolean delivered(INetwork network) {
            for (var item : items) if (network.getItemStorageCache().getList().getCount(item) < item.getCount()) return false;
            for (var fluid : fluids) if (network.getFluidStorageCache().getList().getCount(fluid) < fluid.getAmount()) return false;
            return true;
        }
    }
    private static final Map<INetwork, Parts> RESERVED = new ConcurrentHashMap<>();
    private GridNetworkNode grid;
    private INetwork network;
    private ItemStack output;
    private long deadline;
    private Parts held;
    private Parts waiting;
    private boolean ready;

    public static int limit(INetwork network, ItemStack sample, int size, int flags) {
        var parts = RESERVED.get(network);
        if (parts == null) return size;
        for (var stack : parts.items) {
            if (ItemStack.isSameItemSameTags(stack, sample))
                return Math.min(size, network.getItemStorageCache().getList().getCount(stack) - stack.getCount());
            if ((flags & 1) == 0 && stack.is(sample.getItem())) return 0;
        }
        return size;
    }

    public static int limit(INetwork network, FluidStack sample, int size, int flags) {
        var parts = RESERVED.get(network);
        if (parts == null) return size;
        for (var stack : parts.fluids) {
            if (stack.isFluidEqual(sample))
                return Math.min(size, network.getFluidStorageCache().getList().getCount(stack) - stack.getAmount());
            if ((flags & 1) == 0 && stack.getFluid() == sample.getFluid()) return 0;
        }
        return size;
    }

    void cancel() {
        if (held != null) RESERVED.remove(network, held);
        held = null;
        waiting = null;
        ready = false;
        grid = null;
        network = null;
        output = null;
    }

    void use(ServerPlayer player, GridNetworkNode node, ItemStack sample) {
        if (sample.isEmpty()) { cancel(); tell(player, "Request cleared."); return; }
        if (!FieldKit.access(player, node.getNetwork(), Permission.AUTOCRAFTING, Permission.EXTRACT)) return;
        if (grid == node && !ItemStack.matches(output, sample)) {
            tell(player, "Waiting for " + output + ". Use an empty hand to cancel.");
            return;
        }
        cancel();
        grid = node;
        network = grid.getNetwork();
        output = sample.copy();
        deadline = player.level().getGameTime() + 1200;
        check(player, true);
    }

    void tick(ServerPlayer player) {
        if (grid == null) return;
        if (player.level().getGameTime() >= deadline || !grid.getPos().closerToCenterThan(player.position(), 8)
                || FieldKit.node(player, grid.getPos()) != grid || !grid.isActive() || grid.getNetwork() != network
                || !FieldKit.access(player, network, Permission.AUTOCRAFTING, Permission.EXTRACT)
                || !StoragousAdaptations.permits(player, CRAFTER, held == null ? 1 : 3, grid.getPos(), false)) {
            cancel();
            tell(player, "Request expired or Grid unavailable.");
        } else if (player.tickCount % 20 == 0 && !ready && (waiting == null || waiting.delivered(network) || player.tickCount % 200 == 0)) check(player, false);
    }

    private void check(ServerPlayer player, boolean manual) {
        var rank = StoragousAdaptations.rank(player, CRAFTER);
        if (held != null) RESERVED.remove(network, held);
        held = null;
        if (RESERVED.containsKey(network)) {
            if (manual) tell(player, "Another job has priority. Your request waits.");
            return;
        }
        var manager = network.getCraftingManager();
        var result = manager.create(output.copyWithCount(1), output.getCount());
        if (result.isOk() && result.getTask() != null) {
            if (!manual && rank < 3) {
                ready = true;
                tell(player, "Parts ready. Repeat your request to start.");
                return;
            }
            cancel();
            manager.start(result.getTask());
            tell(player, "Crafter started.");
            return;
        }
        if (result.getType() != CalculationResultType.MISSING || result.getPreviewElements().size() > 128) {
            cancel();
            tell(player, "Check patterns. Limit: 128 parts.");
            return;
        }
        var items = new ArrayList<ItemStack>();
        var fluids = new ArrayList<FluidStack>();
        for (var element : result.getPreviewElements()) {
            if (!(element instanceof PreviewAccess preview)) continue;
            int missing = element.doesDisableTaskStarting() ? preview.auram$missing() : 0;
            int total = missing + preview.auram$available();
            if (total <= 0) continue;
            String name;
            if (element instanceof ItemCraftingPreviewElement item) {
                items.add(item.getStack().copyWithCount(total));
                name = item.getStack().getHoverName().getString();
            } else if (element instanceof FluidCraftingPreviewElement fluid) {
                var stack = fluid.getStack().copy();
                stack.setAmount(total);
                fluids.add(stack);
                name = "mB " + stack.getDisplayName().getString();
            } else continue;
            if (manual && rank >= 2 && missing > 0) tell(player, "Missing " + missing + " × " + name);
        }
        waiting = new Parts(items, fluids);
        if (rank >= 3) {
            held = waiting;
            RESERVED.put(network, held);
        }
        if (manual) tell(player, held == null ? "Request open for one minute." : "Reserved for one minute. Auto-start on delivery.");
    }
}
