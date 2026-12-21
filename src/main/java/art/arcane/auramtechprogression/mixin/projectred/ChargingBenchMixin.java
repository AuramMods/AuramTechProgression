package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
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
