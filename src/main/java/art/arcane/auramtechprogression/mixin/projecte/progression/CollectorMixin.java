package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import moze_intel.projecte.gameObjs.block_entities.CollectorMK1BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CollectorMK1BlockEntity.class)
abstract class CollectorMixin {
    @WrapMethod(method = "updateEmc", remap = false)
    private void auram$paidFuelUpgrade(Operation<Void> original) {
        var machine = (CollectorMK1BlockEntity) (Object) this;
        var tray = machine.getAux();
        int before = tray.getStackInSlot(CollectorMK1BlockEntity.UPGRADE_SLOT).getCount();
        original.call();
        if (tray.getStackInSlot(CollectorMK1BlockEntity.UPGRADE_SLOT).getCount() > before)
            EquivalenceProgress.work(EquivalenceProgress.owner(machine), "collector/fuel", 11, "collector", 1, 12);
    }

    @WrapOperation(method = "updateEmc", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lmoze_intel/projecte/gameObjs/block_entities/CollectorMK1BlockEntity;sendToAllAcceptors(J)J"))
    private long auram$paidTransfer(CollectorMK1BlockEntity machine, long amount, Operation<Long> original) {
        long sent = original.call(machine, amount);
        if (sent > 0) EquivalenceProgress.work(EquivalenceProgress.owner(machine), "collector/feed", 9, "collector", 0, 0);
        return sent;
    }
}
