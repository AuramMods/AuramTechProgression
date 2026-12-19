package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations;
import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mrtjp.projectred.core.power.PowerConductor;
import mrtjp.projectred.fabrication.tile.PlottingTableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlottingTableBlockEntity.class, remap = false)
abstract class PlottingTableMixin {
    @WrapOperation(method = "tickWork", at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/core/power/PowerConductor;applyPower(D)V"), require = 1)
    private void auram$calibratedLoad(PowerConductor conductor, double watts, Operation<Void> original) {
        var table = (PlottingTableBlockEntity) (Object) this;
        var player = ElectricianWorkshop.operator(table, table.getInventory(), 1, false);
        int draw = ElectricianAdaptations.benefit(player, ElectricianAdaptations.Perk.PLOT);
        original.call(conductor, draw > 0 && watts < 0 ? Math.max(watts, -draw) : watts);
    }
}
