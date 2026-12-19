package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations;
import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.server.level.ServerPlayer;
import mrtjp.projectred.expansion.tile.ChargingBenchBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ChargingBenchBlockEntity.class, remap = false)
abstract class ChargingBenchMixin {
    @WrapOperation(method = "tryChargeItemInSlot", at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/expansion/tile/ChargingBenchBlockEntity;getChargeSpeed()I"), require = 1)
    private int auram$tuneCharge(ChargingBenchBlockEntity bench, Operation<Integer> original, int slot) {
        int base = original.call(bench);
        var player = ElectricianWorkshop.operator(bench, bench.getInventory(), slot, true);
        int rankRate = ElectricianAdaptations.benefit(player, ElectricianAdaptations.Perk.CHARGE);
        return Math.max(base, rankRate);
    }

    @Inject(method = "tryChargeItemInSlot", at = @At("HEAD"), require = 1)
    private void auram$trackContributor(int slot, CallbackInfoReturnable<Boolean> callback,
                                        @Share("auram$operator")
                                        LocalRef<ServerPlayer> operator) {
        var bench = (ChargingBenchBlockEntity) (Object) this;
        operator.set(ElectricianWorkshop.operator(bench, bench.getInventory(), slot, true));
    }

    @Inject(method = "tryChargeItemInSlot", at = @At("RETURN"), require = 1)
    private void auram$chargeReceipt(int slot, CallbackInfoReturnable<Boolean> callback,
                                     @Share("auram$operator")
                                     LocalRef<ServerPlayer> operator) {
        var bench = (ChargingBenchBlockEntity) (Object) this;
        ElectricianWorkshop.charged(operator.get(), bench.getInventory(), slot, callback.getReturnValueZ());
    }
}
