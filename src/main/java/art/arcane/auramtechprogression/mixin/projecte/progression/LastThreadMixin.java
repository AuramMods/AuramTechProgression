package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.LastThread;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class LastThreadMixin {
    @Inject(method = "hurt", at = @At("RETURN"), cancellable = true)
    private void auram$catchTool(int amount, RandomSource random, ServerPlayer player, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && player != null && LastThread.catchTool(player, (ItemStack) (Object) this)) {
            result.setReturnValue(false);
        }
    }
}
