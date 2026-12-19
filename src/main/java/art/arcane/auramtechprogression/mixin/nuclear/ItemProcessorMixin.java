package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import nc.processor.ItemProcessorBlockEntity;
import nc.recipe.ItemProcessorRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ItemProcessorBlockEntity.class, remap = false)
abstract class ItemProcessorMixin {
    @WrapMethod(method = "reserve")
    private void auram$reserve(ItemProcessorRecipe recipe, Operation<Void> original) {
        var reserved = NuclearWorkshop.reserve((ItemProcessorBlockEntity) (Object) this);
        original.call(recipe);
        reserved.run();
    }

    @WrapMethod(method = "restoreReservation")
    private boolean auram$cancelReservation(Operation<Boolean> original) {
        boolean restored = original.call();
        if (restored) NuclearWorkshop.invalidate((ItemProcessorBlockEntity) (Object) this);
        return restored;
    }

    @Inject(method = "process", at = @At(value = "INVOKE",
            target = "Lnc/processor/ItemProcessorBlockEntity;autoEject(Lnet/minecraft/world/level/Level;)V"))
    private void auram$finished(CallbackInfoReturnable<Boolean> callback) {
        NuclearWorkshop.completed((ItemProcessorBlockEntity) (Object) this, "shop/process", 12, "processor", 24);
    }
}
