package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.zerono.mods.extremereactors.gamecontent.multiblock.energizer.part.EnergizerChargingPortEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.part.ReactorChargingPortEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.part.TurbineChargingPortEntity;
import it.zerono.mods.zerocore.base.multiblock.part.io.power.charging.ChargingPortHandlerForgeEnergy;
import it.zerono.mods.zerocore.lib.data.WideAmount;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChargingPortHandlerForgeEnergy.class, remap = false)
public abstract class ChargingPortMixin {
    @WrapOperation(method = "outputEnergy", at = @At(value = "INVOKE",
            target = "Lit/zerono/mods/zerocore/lib/data/WideAmount;add(Lit/zerono/mods/zerocore/lib/data/WideAmount;)Lit/zerono/mods/zerocore/lib/data/WideAmount;"))
    private WideAmount auram$acceptedEnergy(WideAmount total, WideAmount offered, Operation<WideAmount> original,
                                          @Local(ordinal = 1) int transferred) {
        var part = ((ChargingPortHandlerForgeEnergy<?, ?>) (Object) this).getPart();
        if (!(part instanceof EnergizerChargingPortEntity || part instanceof ReactorChargingPortEntity
                || part instanceof TurbineChargingPortEntity)) return original.call(total, offered);
        if (transferred > 0 && part instanceof EnergizerChargingPortEntity) {
            part.getMultiblockController().ifPresent(machine -> ExtremismProgress.machineWork(
                    ExtremismProgress.operator(machine), "energizer/charged", 22, "charging", 1, 16));
        }
        // Native accounting charged the source the offered FE even when the item accepted less.
        return original.call(total, WideAmount.asImmutable(Math.max(0, transferred)));
    }
}
