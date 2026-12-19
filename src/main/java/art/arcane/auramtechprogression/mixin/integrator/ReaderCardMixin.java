package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorNetwork;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import org.cyclops.integrateddynamics.inventory.container.ContainerPartReader;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ContainerPartReader.class, remap = false)
abstract class ReaderCardMixin {
    @Shadow @Final
    private Container outputSlots;

    @WrapOperation(method = "onDirty", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/Container;removeItem(II)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$written(Container inventory, int slot, int count, Operation<ItemStack> original) {
        var removed = original.call(inventory, slot, count);
        var menu = (ContainerPartReader) (Object) this;
        if (!removed.isEmpty()) IntegratorNetwork.card(menu.getPlayerIInventory().player, removed, outputSlots.getItem(slot));
        return removed;
    }
}
