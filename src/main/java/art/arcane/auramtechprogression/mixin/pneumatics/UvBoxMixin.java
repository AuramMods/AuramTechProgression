package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsMachines;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.desht.pneumaticcraft.common.block.entity.UVLightBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = UVLightBoxBlockEntity.class, remap = false)
abstract class UvBoxMixin {
    @ModifyReturnValue(method = "ticksPerProgress", at = @At("RETURN"))
    private int auram$interval(int oldTicks) {
        return PneumaticsMachines.exposureInterval((UVLightBoxBlockEntity) (Object) this, oldTicks);
    }

    @WrapMethod(method = "tickServer")
    private void auram$recordExposure(Operation<Void> original) {
        PneumaticsMachines.expose((UVLightBoxBlockEntity) (Object) this, () -> original.call());
    }
}
