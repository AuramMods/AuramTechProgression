package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations;
import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.common.blocks.metal.ChargingStationBlockEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ChargingStationBlockEntity.class, remap = false)
abstract class ChargingWorkMixin {
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(II)I"))
    private int auram$increaseChargingThroughput(int rate) {
        var charger = (ChargingStationBlockEntity) (Object) this;
        int bonus = EngineerAdaptations.benefit(EngineerProgress.owner(charger), EngineerAdaptations.Perk.CHARGE);
        return bonus == 0 ? rate : (int) Math.min(Integer.MAX_VALUE, (long) rate * (100 + bonus) / 100);
    }

    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/common/util/EnergyHelper;insertFlux(Lnet/minecraftforge/common/capabilities/ICapabilityProvider;IZ)I",
            ordinal = 1))
    private int auram$recordCharge(ICapabilityProvider device, int offered, boolean simulate, Operation<Integer> vanilla) {
        int accepted = vanilla.call(device, offered, simulate);
        if (accepted > 0) {
            var owner = EngineerProgress.owner((ChargingStationBlockEntity) (Object) this);
            if (!EngineerProgress.has(owner, "work/charging_station"))
                EngineerProgress.work(owner, "work/charging_station", 11, "charging", 0, 0);
        }
        return accepted;
    }

    @Inject(method = "interact", at = @At("RETURN"))
    private void auram$adoptCharger(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Player player) {
        var charger = (ChargingStationBlockEntity) (Object) this;
        if (cir.getReturnValueZ() && !charger.inventory.get(0).isEmpty()) EngineerProgress.establishOwner(charger, player);
    }
}
