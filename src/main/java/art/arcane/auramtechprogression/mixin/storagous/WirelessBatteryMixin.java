package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations;
import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.refinedmods.refinedstorage.api.network.item.INetworkItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.energy.IEnergyStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {
        "com.refinedmods.refinedstorage.apiimpl.network.item.WirelessGridNetworkItem",
        "com.refinedmods.refinedstorage.apiimpl.network.item.WirelessFluidGridNetworkItem",
        "com.refinedmods.refinedstorage.apiimpl.network.item.WirelessCraftingMonitorNetworkItem",
        "com.refinedmods.refinedstorageaddons.apiimpl.network.item.WirelessCraftingGridNetworkItem"
}, remap = false)
abstract class WirelessBatteryMixin {
    @WrapOperation(method = "lambda$drainEnergy$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/energy/IEnergyStorage;extractEnergy(IZ)I"))
    private int auram$payBattery(IEnergyStorage storage, int energy, boolean simulate, Operation<Integer> original) {
        if (simulate || energy <= 0 || !(((INetworkItem) (Object) this).getPlayer() instanceof ServerPlayer player)) {
            return original.call(storage, energy, simulate);
        }
        int percent = StoragousAdaptations.benefit(player, StoragousAdaptations.Perk.BATTERY);
        int paid = original.call(storage, StoragousAdaptations.shorter(energy, percent), false);
        if (paid > 0) StoragousProgress.work(player, "wireless/paid", 12, "wireless_work", 1, 16);
        return paid;
    }
}
