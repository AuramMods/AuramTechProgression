package art.arcane.auramtechprogression.mixin.networking;

import appeng.parts.automation.IOBusPart;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = IOBusPart.class, remap = false)
abstract class BusBudgetMixin {
    @ModifyReturnValue(method = "getOperationsPerTick", at = @At("RETURN"))
    private int networking$budget(int operations) {
        var bus = (IOBusPart) (Object) this;
        var owner = NetworkingProgress.owner(bus.getMainNode().getNode());
        return operations + NetworkingAdaptations.benefit(owner, NetworkingAdaptations.Perk.BUS);
    }
}
