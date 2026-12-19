package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.implementations.items.IAEItemPowerStorage;
import appeng.blockentity.misc.ChargerBlockEntity;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChargerBlockEntity.class, remap = false)
abstract class ChargerWorkMixin {
    @ModifyExpressionValue(method = "doWork", at = @At(value = "INVOKE",
            target = "Lappeng/core/AEConfig;getChargerChargeRate()D"))
    private double networking$chargeRate(double rate) {
        var charger = (ChargerBlockEntity) (Object) this;
        var player = NetworkingProgress.owner(charger.getMainNode().getNode());
        int rank = NetworkingAdaptations.benefit(player, NetworkingAdaptations.Perk.CHARGE);
        return rate * (1.0 + rank / 100.0);
    }

    @WrapMethod(method = "doWork")
    private void networking$committedCharge(int elapsedTicks, Operation<Void> original) {
        var charger = (ChargerBlockEntity) (Object) this;
        var inventory = charger.getInternalInventory();
        ItemStack input = inventory.getStackInSlot(0);
        var player = input.isEmpty() ? null : NetworkingProgress.owner(charger.getMainNode().getNode());
        if (player == null) {
            original.call(elapsedTicks);
            return;
        }
        double before = input.getItem() instanceof IAEItemPowerStorage device ? device.getAECurrentPower(input) : 0;
        original.call(elapsedTicks);
        ItemStack result = inventory.getStackInSlot(0);
        if (result.isEmpty()) return;
        if (!input.is(result.getItem())) {
            NetworkingProgress.work(player, "charger/work", 10, "charger", 0, 0);
            NetworkingProgress.product(player, "charge", result, 7);
        } else if (result.getItem() instanceof IAEItemPowerStorage device && device.getAECurrentPower(result) > before) {
            NetworkingProgress.work(player, "charger/work", 10, "charger", 0, 0);
            NetworkingProgress.work(player, "charger/device", 8, "charge_tools", 1, 14);
        }
    }
}
