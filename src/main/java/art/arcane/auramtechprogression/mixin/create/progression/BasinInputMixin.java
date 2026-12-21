package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.TestKitchen;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinInventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BasinInventory.class, remap = false)
abstract class BasinInputMixin {
    @Shadow private BasinBlockEntity blockEntity;

    @Inject(method = "insertItem", at = @At("HEAD"), cancellable = true)
    private void auram$returnWrongItem(int slot, ItemStack stack, boolean simulate, CallbackInfoReturnable<ItemStack> result) {
        if (blockEntity.inputInventory == (Object) this && !TestKitchen.accepts(blockEntity, stack)) result.setReturnValue(stack);
    }
}
