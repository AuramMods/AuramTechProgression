package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations;
import art.arcane.auramtechprogression.compat.enderio.EnderProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.enderio.enderio.content.machines.stirling_generator.StirlingGeneratorBlockEntity", remap = false)
abstract class StirlingGeneratorMixin {
    @Shadow private int burnTime;

    @ModifyExpressionValue(method = "igniteFuel()V", at = @At(value = "INVOKE",
            target = "Lcom/enderio/enderio/content/machines/stirling_generator/StirlingGeneratorBlockEntity;getFuelEfficiency()I"))
    private int auram$longerBurn(int original) {
        return EnderAdaptations.fuelEfficiency((BlockEntity) (Object) this, original);
    }

    @Inject(method = "igniteFuel()V", at = @At("RETURN"))
    private void auram$consumedFuel(CallbackInfo ci) {
        if (burnTime > 0) EnderProgress.litGenerator((BlockEntity) (Object) this);
    }
}
