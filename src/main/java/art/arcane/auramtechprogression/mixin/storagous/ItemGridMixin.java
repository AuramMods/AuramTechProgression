package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.apiimpl.network.grid.handler.ItemGridHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ItemGridHandler.class, remap = false)
abstract class ItemGridMixin {
    @WrapOperation(method = "onExtract(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/UUID;II)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;extractItem(Lnet/minecraft/world/item/ItemStack;ILcom/refinedmods/refinedstorage/api/util/Action;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$extractedItem(INetwork network, ItemStack requested, int count, Action action, Operation<ItemStack> original,
                                        @Local(argsOnly = true) ServerPlayer player) {
        var received = original.call(network, requested, count, action);
        if (action == Action.PERFORM && !received.isEmpty()) StoragousProgress.grid(player, "item", "out");
        return received;
    }

    @WrapOperation(method = {"onInsert", "onInsertHeldItem"}, at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;insertItem(Lnet/minecraft/world/item/ItemStack;ILcom/refinedmods/refinedstorage/api/util/Action;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$insertedItem(INetwork network, ItemStack stack, int count, Action action, Operation<ItemStack> original,
                                       @Local(argsOnly = true) ServerPlayer player) {
        var remainder = original.call(network, stack, count, action);
        if (action == Action.PERFORM && remainder.getCount() < count) StoragousProgress.grid(player, "item", "in");
        return remainder;
    }
}
