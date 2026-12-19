package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelBlockEntity;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CrushingWheelControllerBlockEntity.class, remap = false)
abstract class CrusherWorkMixin {
    @Inject(method = "applyRecipe", at = @At("TAIL"))
    private void auram$crushedMaterials(CallbackInfo ci) {
        var controller = (CrushingWheelControllerBlockEntity) (Object) this;
        var level = controller.getLevel();
        if (level == null || level.isClientSide || controller.inventory.getStackInSlot(1).isEmpty()) return;
        ServerPlayer worker = null;
        for (Direction direction : Direction.values()) {
            var tile = level.getBlockEntity(controller.getBlockPos().relative(direction));
            if (!(tile instanceof CrushingWheelBlockEntity)) continue;
            ServerPlayer candidate = CreationistProgress.owner(tile);
            if (candidate == null) continue;
            if (worker != null && worker != candidate) return;
            worker = candidate;
        }
        CreationistProgress.work(worker, "work/crush", 17, 2, 34);
    }
}
