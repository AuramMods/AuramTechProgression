package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations;
import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import mrtjp.projectred.fabrication.tile.PackagingTableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PackagingTableBlockEntity.class, remap = false)
abstract class PackagingTableMixin {
    @Inject(method = "startWork", at = @At("RETURN"), cancellable = true, require = 1)
    private void auram$packageTiming(CallbackInfoReturnable<Integer> callback) {
        var table = (PackagingTableBlockEntity) (Object) this;
        var player = ElectricianWorkshop.operator(table, table.getInventory(), 4, false);
        int duration = ElectricianAdaptations.benefit(player, ElectricianAdaptations.Perk.PACKAGE);
        if (duration > 0) callback.setReturnValue(Math.min(duration, callback.getReturnValueI()));
    }
}
