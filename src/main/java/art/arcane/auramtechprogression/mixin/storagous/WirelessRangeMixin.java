package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.FieldKit;
import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.network.item.INetworkItem;
import com.refinedmods.refinedstorage.apiimpl.network.item.NetworkItemManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import com.refinedmods.refinedstorage.item.WirelessGridItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = NetworkItemManager.class, remap = false)
abstract class WirelessRangeMixin {
    @WrapOperation(method = "open", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/item/INetworkItem;onOpen(Lcom/refinedmods/refinedstorage/api/network/INetwork;)Z"))
    private boolean auram$wirelessOpened(INetworkItem item, INetwork network, Operation<Boolean> original,
                                        @Local(argsOnly = true) ItemStack stack) {
        boolean opened = original.call(item, network);
        if (opened && auram$supportedTool(stack) && item.getPlayer() instanceof ServerPlayer player) {
            StoragousProgress.work(player, "wireless/open", 14, "wireless", 0, 0);
            if (stack.getItem() instanceof WirelessGridItem) FieldKit.opened(player, network, stack);
        }
        return opened;
    }

    private static boolean auram$supportedTool(ItemStack stack) {
        String mod = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
        return StoragousProgress.MOD.equals(mod) || StoragousProgress.WIRELESS_ADDON.equals(mod);
    }
}
