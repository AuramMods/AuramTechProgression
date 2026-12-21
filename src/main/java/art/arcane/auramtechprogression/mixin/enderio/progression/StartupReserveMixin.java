package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.BlackStart;
import com.enderio.enderio.foundation.block.entity.PoweredMachineBlockEntity;
import com.enderio.enderio.foundation.energy.PoweredMachineEnergyStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = PoweredMachineEnergyStorage.class, remap = false)
abstract class StartupReserveMixin {
    @Shadow @Final private PoweredMachineBlockEntity machine;

    @ModifyVariable(method = "extractEnergy(IZ)I", at = @At("HEAD"), argsOnly = true)
    private int auram$holdCharge(int requested) {
        return BlackStart.limit(machine, requested);
    }
}
