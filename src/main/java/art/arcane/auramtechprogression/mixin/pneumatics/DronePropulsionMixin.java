package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.RescueDrone;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DroneEntity.class, remap = false)
abstract class DronePropulsionMixin {
    @Shadow private boolean disabledByHacking;

    @Inject(method = {"tick", "m_8119_"}, at = @At("TAIL"))
    private void auram$mission(CallbackInfo callback) {
        RescueDrone.tick((DroneEntity) (Object) this, disabledByHacking);
    }
}
