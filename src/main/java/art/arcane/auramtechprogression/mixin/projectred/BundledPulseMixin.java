package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.PocketRemote;
import mrtjp.projectred.transmission.part.BundledCablePart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BundledCablePart.class, remap = false)
abstract class BundledPulseMixin {
    @Inject(method = "calculateSignal", at = @At("RETURN"), require = 1)
    private void auram$pulse(CallbackInfoReturnable<byte[]> callback) {
        PocketRemote.apply((BundledCablePart) (Object) this, callback.getReturnValue());
    }
}
