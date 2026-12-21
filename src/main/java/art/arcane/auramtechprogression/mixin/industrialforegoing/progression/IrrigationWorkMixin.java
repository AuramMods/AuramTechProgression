package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.agriculturehusbandry.tile.HydroponicBedTile;
import com.buuz135.industrial.block.tile.IndustrialWorkingTile;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = HydroponicBedTile.class, remap = false)
abstract class IrrigationWorkMixin {
    @WrapMethod(method = "work")
    private IndustrialWorkingTile<?>.WorkAction auram$workedCrop(Operation<IndustrialWorkingTile<?>.WorkAction> original) {
        var tile = (HydroponicBedTile) (Object) this;
        var level = tile.getLevel();
        if (level == null || level.isClientSide) return original.call();
        var pos = tile.getBlockPos().above();
        var before = level.getBlockState(pos);
        var result = original.call();
        if (result.getEnergyConsumed() > 0 && before != level.getBlockState(pos)) {
            IndustrialistProgress.work(tile, "farm/hydroponic", 16, 2, 32);
        }
        return result;
    }
}
