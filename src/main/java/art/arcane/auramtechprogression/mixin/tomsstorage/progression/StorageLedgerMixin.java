package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import art.arcane.auramtechprogression.compat.accounting.PostingSlip;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.tom.storagemod.gui.StorageTerminalMenu;
import com.tom.storagemod.tile.StorageTerminalBlockEntity;
import com.tom.storagemod.util.StoredItemStack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = StorageTerminalMenu.class, remap = false)
abstract class StorageLedgerMixin extends AbstractContainerMenu {
    @Shadow protected Inventory pinv;
    @Shadow protected int playerSlotsStart;
    @Shadow protected StorageTerminalBlockEntity te;

    protected StorageLedgerMixin(MenuType<?> type, int id) {
        super(type, id);
    }

    @WrapMethod(method = "onInteract")
    private void auram$committedClick(StoredItemStack clicked, StorageTerminalMenu.SlotAction action,
                                      boolean modifier, Operation<Void> original) {
        if (action == StorageTerminalMenu.SlotAction.SPACE_CLICK) {
            original.call(clicked, action, modifier);
            return;
        }
        boolean goesToInventory = action == StorageTerminalMenu.SlotAction.SHIFT_PULL
                || action == StorageTerminalMenu.SlotAction.PULL_ONE && modifier;
        if (goesToInventory) {
            ItemStack type = clicked == null ? ItemStack.EMPTY : clicked.getStack();
            int before = auram$count(type);
            original.call(clicked, action, modifier);
            AccountingProgress.transfer(pinv.player, type, auram$count(type) - before, false);
            return;
        }
        ItemStack cursor = getCarried();
        int before = cursor.getCount();
        ItemStack type = cursor.copyWithCount(1);
        var slip = PostingSlip.before(pinv.player, te, type);
        original.call(clicked, action, modifier);
        ItemStack current = getCarried();
        int delta = current.getCount() - before;
        AccountingProgress.transfer(pinv.player, delta < 0 ? type : current, Math.abs(delta), delta < 0);
        if (delta < 0 && slip != null) slip.commit(-delta);
    }

    @WrapMethod(method = "quickMoveStack", remap = true)
    private ItemStack auram$committedShiftDeposit(Player player, int index, Operation<ItemStack> original) {
        if (te == null || index <= playerSlotsStart || index < 0 || index >= slots.size()) {
            return original.call(player, index);
        }
        Slot slot = slots.get(index);
        ItemStack before = slot.getItem();
        int count = before.getCount();
        ItemStack type = before.copyWithCount(1);
        var slip = PostingSlip.before(player, te, type);
        ItemStack result = original.call(player, index);
        AccountingProgress.transfer(player, type, count - slot.getItem().getCount(), true);
        if (slip != null) slip.commit(count - slot.getItem().getCount());
        return result;
    }

    @Unique
    private int auram$count(ItemStack type) {
        if (type.isEmpty()) return 0;
        int count = 0;
        for (ItemStack stack : pinv.items) {
            if (ItemStack.isSameItemSameTags(type, stack)) count += stack.getCount();
        }
        return count;
    }
}
