package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations;
import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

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

    @ModifyConstant(method = "update", constant = @Constant(intValue = 10, ordinal = 1))
    private int auram$transferCooldown(int ticks) {
        return AccountingAdaptations.dispatchCooldown((BasicInventoryHopperBlockEntity) (Object) this, ticks);
    }
}
