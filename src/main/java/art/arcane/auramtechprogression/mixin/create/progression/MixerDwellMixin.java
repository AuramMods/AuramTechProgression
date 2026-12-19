package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MechanicalMixerBlockEntity.class, remap = false)
abstract class MixerDwellMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;clamp(III)I", remap = true))
    private int auram$recipeDwell(int original) {
        return CreationistAdaptations.mixDuration((MechanicalMixerBlockEntity) (Object) this, original);
    }
}
