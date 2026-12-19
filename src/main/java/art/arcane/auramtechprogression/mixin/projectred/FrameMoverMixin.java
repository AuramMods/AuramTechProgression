package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import mrtjp.projectred.api.MovementDescriptor;
import mrtjp.projectred.expansion.tile.BaseFrameMoverBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BaseFrameMoverBlockEntity.class, remap = false)
abstract class FrameMoverMixin {
    @Shadow private MovementDescriptor descriptor;
    @Unique private boolean auram$recordedMove;

    @Inject(method = "beginMove", at = @At("HEAD"), require = 1)
    private void auram$startMove(CallbackInfo callback) {
        auram$recordedMove = false;
    }

    @Inject(method = "tick", at = @At("RETURN"), require = 1)
    private void auram$recordMove(CallbackInfo callback) {
        if (descriptor == null || auram$recordedMove
                || descriptor.getStatus() != MovementDescriptor.MovementStatus.FINISHED) return;
        var mover = (BaseFrameMoverBlockEntity) (Object) this;
        if (mover.getLevel() != null && !mover.getLevel().isClientSide) {
            ElectricianWorkshop.commissioned(mover, "workshop/frame_move");
            auram$recordedMove = true;
        }
    }
}
