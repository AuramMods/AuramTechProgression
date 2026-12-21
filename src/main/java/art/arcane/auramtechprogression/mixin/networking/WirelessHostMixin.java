package art.arcane.auramtechprogression.mixin.networking;

import appeng.helpers.WirelessTerminalMenuHost;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WirelessTerminalMenuHost.class, remap = false)
abstract class WirelessHostMixin {
    @Unique private boolean networking$confirmed;

    @Inject(method = "onBroadcastChanges", at = @At("RETURN"))
    private void networking$acceptedSession(AbstractContainerMenu menu, CallbackInfoReturnable<Boolean> ci) {
        if (networking$confirmed || !ci.getReturnValueZ()) return;
        networking$confirmed = true;
        var host = (WirelessTerminalMenuHost) (Object) this;
        NetworkingProgress.work(host.getPlayer(), "wireless/open", 13, "wireless", 0, 0);
    }
}
