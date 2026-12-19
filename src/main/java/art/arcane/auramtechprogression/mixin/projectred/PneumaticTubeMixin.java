package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import mrtjp.projectred.expansion.part.PneumaticTubePart;
import mrtjp.projectred.expansion.part.PneumaticTubePayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PneumaticTubePart.class, remap = false)
abstract class PneumaticTubeMixin {
    @Inject(method = "onPayloadReachedOutput", at = @At("RETURN"), require = 1)
    private void auram$noteDelivery(int id, PneumaticTubePayload payload, CallbackInfoReturnable<Boolean> result) {
        var tube = (PneumaticTubePart) (Object) this;
        if (result.getReturnValueZ() && payload.getItemStack().isEmpty()) {
            ElectricianWorkshop.commissioned(tube.tile(), "workshop/tube_delivery");
        }
    }
}
