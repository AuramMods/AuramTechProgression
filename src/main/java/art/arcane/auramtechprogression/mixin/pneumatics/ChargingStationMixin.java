package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsMachines;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.desht.pneumaticcraft.api.tileentity.IAirHandler;
import me.desht.pneumaticcraft.common.block.entity.ChargingStationBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChargingStationBlockEntity.class, remap = false)
abstract class ChargingStationMixin {
    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I", ordinal = 2))
    private int auram$chargeRate(int rate, int available, Operation<Integer> original, @Local IAirHandler target) {
        var station = (ChargingStationBlockEntity) (Object) this;
        return original.call(PneumaticsMachines.chargeLimit(station, target, rate), available);
    }

    @WrapMethod(method = "tickServer")
    private void auram$recordCharge(Operation<Void> original) {
        PneumaticsMachines.charge((ChargingStationBlockEntity) (Object) this, () -> original.call());
    }
}
