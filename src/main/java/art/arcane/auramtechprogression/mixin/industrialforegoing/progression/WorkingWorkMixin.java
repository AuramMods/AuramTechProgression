package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.tile.IndustrialWorkingTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = IndustrialWorkingTile.class, remap = false)
abstract class WorkingWorkMixin {
    @WrapOperation(method = "lambda$new$0", at = @At(value = "INVOKE",
            target = "Lcom/buuz135/industrial/block/tile/IndustrialWorkingTile;work()Lcom/buuz135/industrial/block/tile/IndustrialWorkingTile$WorkAction;"))
    private IndustrialWorkingTile<?>.WorkAction auram$paidOperation(IndustrialWorkingTile<?> tile,
                                                                    Operation<IndustrialWorkingTile<?>.WorkAction> original) {
        var result = original.call(tile);
        IndustrialistProgress.working(tile, result);
        return result;
    }
}
