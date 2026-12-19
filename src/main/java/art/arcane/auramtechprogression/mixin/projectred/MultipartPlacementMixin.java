package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianProgress;
import codechicken.multipart.api.ItemMultipart;
import codechicken.multipart.util.MultipartPlaceContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ItemMultipart.class, remap = false)
abstract class MultipartPlacementMixin {
    @Inject(method = "place", at = @At("RETURN"), require = 1)
    private void auram$registeredPart(MultipartPlaceContext context, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && context.getPlayer() instanceof ServerPlayer player) {
            ElectricianProgress.installed(player, BuiltInRegistries.ITEM.getKey((Item) (Object) this));
        }
    }
}
