package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsEquipment;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.desht.pneumaticcraft.common.capabilities.BasicAirHandler;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DroneEntity.class, remap = false)
abstract class DronePropulsionMixin {
    @WrapOperation(method = {"tick", "m_8119_"}, at = @At(value = "INVOKE", ordinal = 2,
            target = "Lme/desht/pneumaticcraft/common/capabilities/BasicAirHandler;addAir(I)V"))
    private void auram$accelerate(BasicAirHandler handler, int cost, Operation<Void> original) {
        int adjusted = PneumaticsEquipment.propeller((DroneEntity) (Object) this, cost);
        if (adjusted != 0) original.call(handler, adjusted);
    }
}
