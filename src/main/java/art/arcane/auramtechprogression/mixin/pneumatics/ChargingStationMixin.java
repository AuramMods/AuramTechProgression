package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsMachines;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import me.desht.pneumaticcraft.common.block.entity.ChargingStationBlockEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ChargingStationBlockEntity.class, remap = false)
abstract class ChargingStationMixin {
    @WrapMethod(method = "tickServer")
    private void auram$recordCharge(Operation<Void> original) {
        PneumaticsMachines.charge((ChargingStationBlockEntity) (Object) this, () -> original.call());
    }
}
