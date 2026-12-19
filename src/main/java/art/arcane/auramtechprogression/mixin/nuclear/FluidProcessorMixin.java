package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearWorkshop;
import nc.processor.FluidProcessorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = FluidProcessorBlockEntity.class, remap = false)
abstract class FluidProcessorMixin {
    @Inject(method = "process", at = @At(value = "INVOKE",
            target = "Lnc/processor/FluidProcessorBlockEntity;autoEject(Lnet/minecraft/world/level/Level;)V"))
    private void auram$finished(CallbackInfoReturnable<Boolean> callback) {
        NuclearWorkshop.completed((FluidProcessorBlockEntity) (Object) this, "shop/process", 12, "processor", 24);
    }
}
