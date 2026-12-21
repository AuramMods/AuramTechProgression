package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.ReactorTrial;
import nc.multiblock.fission.FissionFuelCell;
import nc.multiblock.fission.SaltVessel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {FissionFuelCell.class, SaltVessel.class}, remap = false)
abstract class FissionPreviewMixin {
    @Inject(method = "preview", at = @At("HEAD"), cancellable = true)
    private void auram$preview(CallbackInfoReturnable<Object> result) {
        Object sample = ReactorTrial.preview(this);
        if (sample != null) result.setReturnValue(sample);
    }
}
