package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.networking.IGrid;
import appeng.parts.automation.ImportBusPart;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ImportBusPart.class, remap = false)
abstract class ImportBusWorkMixin {
    @Inject(method = "doBusWork", at = @At("RETURN"))
    private void networking$worked(IGrid grid, CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ()) {
            var bus = (ImportBusPart) (Object) this;
            NetworkingProgress.bus(bus.getMainNode().getNode(), "import");
        }
    }
}
