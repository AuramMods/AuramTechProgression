package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations;
import mrtjp.projectred.expansion.item.ElectricScrewdriverItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ElectricScrewdriverItem.class, remap = false)
abstract class ElectricDriverWearMixin {
    @Inject(method = "damageScrewdriver", at = @At("HEAD"), cancellable = true, require = 1)
    private void auram$maintainTool(Player actor, ItemStack stack, CallbackInfo callback) {
        if (actor instanceof ServerPlayer player && ElectricianAdaptations.saveToolWear(player)) callback.cancel();
    }
}
