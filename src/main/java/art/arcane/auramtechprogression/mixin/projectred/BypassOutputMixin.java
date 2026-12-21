package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.LiveBypass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mrtjp.projectred.integration.part.RedstoneGatePart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RedstoneGatePart.class, remap = false)
abstract class BypassOutputMixin implements LiveBypass.Ports {
    @Shadow protected abstract int inputMask(int shape);
    @Shadow protected abstract int outputMask(int shape);
    @Shadow protected abstract int getInput(int mask);

    @Override public int auram$inputs() {
        return getInput(inputMask(((RedstoneGatePart) (Object) this).shape()));
    }

    @Override public int auram$outputMask() {
        return outputMask(((RedstoneGatePart) (Object) this).shape());
    }

    @WrapOperation(method = "strongPowerLevel", at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/integration/part/RedstoneGatePart;getOutput(I)I"), require = 1)
    private int auram$bridge(RedstoneGatePart gate, int port, Operation<Integer> original) {
        return LiveBypass.output(gate, original.call(gate, port));
    }
}
