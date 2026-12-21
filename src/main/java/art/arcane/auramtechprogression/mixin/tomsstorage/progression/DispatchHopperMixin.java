package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.StockOrder;
import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import com.tom.storagemod.util.ItemPredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BasicInventoryHopperBlockEntity.class, remap = false)
abstract class DispatchHopperMixin {
    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItemStacked(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;",
            ordinal = 1))
    private ItemStack auram$dispatched(IItemHandler output, ItemStack extracted, boolean simulate, Operation<ItemStack> original) {
        int removed = extracted.getCount();
        ItemStack remainder = original.call(output, extracted, simulate);
        if (!simulate && remainder.getCount() < removed) {
            AccountingProgress.dispatched((BasicInventoryHopperBlockEntity) (Object) this);
        }
        return remainder;
    }

    @Shadow private int cooldown;
    @Shadow private ItemPredicate filterPred;

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void auram$pack(CallbackInfo callback) {
        var hopper = (BasicInventoryHopperBlockEntity) (Object) this;
        if (!StockOrder.controlled(hopper)) return;
        callback.cancel();
        if (cooldown > 0) cooldown--;
        else if (StockOrder.step(hopper, filterPred)) cooldown = 10;
    }

    @Inject(method = "setFilter", at = @At("HEAD"))
    private void auram$resume(ItemStack filter, CallbackInfo callback) {
        StockOrder.release((BasicInventoryHopperBlockEntity) (Object) this);
    }
}
