package art.arcane.auramtechprogression.compat.accounting;

import art.arcane.auramtechprogression.mixin.tomsstorage.progression.HopperAccess;
import com.simibubi.create.content.contraptions.actors.psi.PortableItemInterfaceBlockEntity;
import com.tom.storagemod.block.BasicInventoryHopperBlock;
import com.tom.storagemod.block.InventoryCableConnectorBlock;
import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import com.tom.storagemod.util.ItemPredicate;
import com.tom.storagemod.util.MultiItemHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.*;
import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.Perk.*;
import static art.arcane.auramtechprogression.compat.accounting.Stockroom.*;
import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;

public final class StockOrder {
    private static final String HOLD = "auramAccountingHold";
    private final BasicInventoryHopperBlockEntity hopper;
    private final BlockEntity destination;
    private final Perk perk;
    private final int required;
    private final boolean topUp;
    private final boolean dock;
    private final List<ItemStack> list = new ArrayList<>();
    private IItemHandler source;
    private IItemHandler accepted;

    private StockOrder(BasicInventoryHopperBlockEntity hopper, BlockEntity destination, Perk perk, int required,
                       boolean topUp, boolean dock, List<ItemStack> supplies) {
        this.hopper = hopper;
        this.destination = destination;
        this.perk = perk;
        this.required = required;
        this.topUp = topUp;
        this.dock = dock;
        supplies.forEach(stack -> list.add(stack.copy()));
    }

    static boolean start(ServerPlayer player, BasicInventoryHopperBlockEntity hopper, Perk perk, boolean topUp, List<ItemStack> supplies) {
        if (supplies.isEmpty() || !allowed(player, hopper, perk, 1, true) || AccountingProgress.operator(hopper) != player
                || hopper.getFilter().isEmpty()) return false;
        var facing = hopper.getBlockState().getValue(InventoryCableConnectorBlock.FACING);
        var pos = hopper.getBlockPos().relative(facing);
        if (!permits(player, perk, 1, pos, true)) return false;
        var destination = player.level().getBlockEntity(pos);
        boolean dock = ModList.get().isLoaded("create") && Dock.isInterface(destination);
        int required = perk != CLERK || dock ? 3 : topUp ? 2 : 1;
        if (dock && perk != CLERK || !allowed(player, hopper, perk, required, true)
                || !allowed(player, destination, perk, required, true)
                || !dock && container(player, destination, perk, required, true) == null) return false;
        var field = AccountingField.session(player);
        if (field.order != null && field.order.hopper != hopper && !field.order.hopper.isRemoved() && controlled(field.order.hopper)) return false;
        hopper.setFilter(hopper.getFilter());
        field.order = new StockOrder(hopper, destination, perk, required, topUp, dock, supplies);
        hopper.getPersistentData().putBoolean(HOLD, true);
        hopper.setChanged();
        tell(player, "Order armed. Reapply the hopper filter to resume ordinary transfers.");
        return true;
    }

    public static boolean controlled(BasicInventoryHopperBlockEntity hopper) {
        return hopper.getPersistentData().getBoolean(HOLD);
    }

    public static void release(BasicInventoryHopperBlockEntity hopper) {
        if (controlled(hopper)) {
            hopper.getPersistentData().remove(HOLD);
            hopper.setChanged();
        }
    }

    public static boolean step(BasicInventoryHopperBlockEntity hopper, ItemPredicate filter) {
        if (filter == null || !hopper.getBlockState().getValue(BasicInventoryHopperBlock.ENABLED)) return false;
        var player = AccountingProgress.operator(hopper);
        if (player == null) return false;
        var field = AccountingField.session(player);
        var order = field.order;
        if (order == null || order.hopper != hopper) return false;
        return order.transfer(player, field, filter);
    }

    private boolean transfer(ServerPlayer player, AccountingField field, ItemPredicate filter) {
        if (!allowed(player, hopper, perk, required, true) || !allowed(player, destination, perk, required, true)) return false;
        var facing = hopper.getBlockState().getValue(InventoryCableConnectorBlock.FACING);
        if (!destination.getBlockPos().equals(hopper.getBlockPos().relative(facing))) return false;
        var access = (HopperAccess) hopper;
        var input = access.auram$input().orElse(null);
        var output = access.auram$output().orElse(null);
        if (!(input instanceof MultiItemHandler) || output == null || handler(destination, facing.getOpposite()) != output
                || source != null && source != input || accepted != null && accepted != output
                || !connected(player, hopper.getBlockPos(), hopper.getBlockPos().relative(facing.getOpposite()), input, perk, required)) return false;
        if (dock) {
            if (!Dock.ready(destination)) return false;
        } else {
            var box = container(player, destination, perk, required, true);
            if (box == null || box.raw() != output) return false;
        }
        if (perk == WATCH && field.watch.storage(player, 3, true) != input) return false;
        if (perk == SIGNAL && (field.band == null || !field.band.refill(player, output))) return false;
        source = input;
        accepted = output;
        if (topUp) list.removeIf(stack -> count(output, stack) >= stack.getCount());
        if (list.isEmpty()) {
            field.order = null;
            tell(player, "Order complete. Hopper stopped.");
            return false;
        }
        var bins = bins(player, hopper.getBlockPos(), input, perk, required, true);
        if (bins.stream().anyMatch(bin -> bin.raw() == output)) return false;
        for (var entry : list) {
            var unit = entry.copyWithCount(1);
            if (!filter.test(unit) || !move(player, pick(bins, unit), unit, output)) continue;
            if (!topUp) entry.shrink(1);
            list.removeIf(ItemStack::isEmpty);
            return true;
        }
        return false;
    }

    private static final class Dock {
        static boolean isInterface(BlockEntity tile) { return tile instanceof PortableItemInterfaceBlockEntity; }
        static boolean ready(BlockEntity tile) { return ((PortableItemInterfaceBlockEntity) tile).canTransfer(); }
    }
}
