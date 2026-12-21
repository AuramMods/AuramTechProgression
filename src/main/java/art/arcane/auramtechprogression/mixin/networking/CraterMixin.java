package art.arcane.auramtechprogression.mixin.networking;

import art.arcane.auramtechprogression.compat.networking.ImpactSurvey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "appeng.server.services.compass.CompassRegion", remap = false)
abstract class CraterMixin {
    @Inject(method = "hasSkyStone(II)Z", at = @At("HEAD"), cancellable = true)
    private void networking$skip(int chunkX, int chunkZ, CallbackInfoReturnable<Boolean> result) {
        if (ImpactSurvey.skip(chunkX, chunkZ)) result.setReturnValue(false);
    }
}
