package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IManagedGridNode;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternProviderLogic;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PatternProviderLogic.class, remap = false)
abstract class ProcessingDispatchMixin {
    @Shadow @Final private IManagedGridNode mainNode;

    @Inject(method = "onPushPatternSuccess", at = @At("RETURN"))
    private void networking$processingInputs(IPatternDetails pattern, CallbackInfo ci) {
        if (pattern instanceof AEProcessingPattern) {
            var owner = NetworkingProgress.owner(mainNode.getNode());
            NetworkingProgress.work(owner, "processing/dispatch", 14, "processing", 1, 20);
        }
    }
}
