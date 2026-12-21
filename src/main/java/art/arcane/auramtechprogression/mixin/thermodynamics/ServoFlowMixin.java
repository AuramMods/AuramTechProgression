package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import art.arcane.auramtechprogression.compat.thermal.FlowControl;
import cofh.thermal.dynamics.attachment.FluidTurboServoAttachment;
import cofh.thermal.dynamics.attachment.IAttachment;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"cofh.thermal.dynamics.attachment.FluidServoAttachment",
        "cofh.thermal.dynamics.attachment.FluidTurboServoAttachment"}, remap = false)
abstract class ServoFlowMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void auram$reverse(CallbackInfo callback) {
        if (FlowControl.reversed((IAttachment) (Object) this)) callback.cancel();
    }

    @ModifyExpressionValue(method = "lambda$tick$0", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraftforge/fluids/capability/IFluidHandler;fill(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$acceptedFluid(int accepted) {
        if (accepted > 0) {
            var attachment = (IAttachment) (Object) this;
            ThermodynamicsProgress.fluid(ThermodynamicsProgress.operator(attachment.world().getBlockEntity(attachment.pos())),
                    attachment instanceof FluidTurboServoAttachment);
        }
        return accepted;
    }
}
