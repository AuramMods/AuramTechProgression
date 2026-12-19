package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations;
import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mrtjp.projectred.fabrication.lithography.WaferType;
import mrtjp.projectred.fabrication.tile.LithographyTableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LithographyTableBlockEntity.class, remap = false)
abstract class LithographyTableMixin {
    @WrapOperation(method = "finishWork", at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/fabrication/lithography/WaferType;getDefectRatePerUnitArea()D"), require = 1)
    private double auram$reduceDefects(WaferType wafer, Operation<Double> original) {
        double base = original.call(wafer);
        if (wafer != WaferType.ROUGH_WAFER) return base;
        var table = (LithographyTableBlockEntity) (Object) this;
        var player = ElectricianWorkshop.operator(table, table.getInventory(), 1, false);
        int defects = ElectricianAdaptations.benefit(player, ElectricianAdaptations.Perk.ETCH);
        return defects == 0 ? base : base * defects / 50.0;
    }
}
