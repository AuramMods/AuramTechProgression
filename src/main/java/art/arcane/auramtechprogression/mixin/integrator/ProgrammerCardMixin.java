package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorNetwork;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import org.cyclops.cyclopscore.inventory.SimpleInventory;
import org.cyclops.integrateddynamics.inventory.container.ContainerLogicProgrammerBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ContainerLogicProgrammerBase.class, remap = false)
abstract class ProgrammerCardMixin {
    @WrapOperation(method = "onDirty", at = @At(value = "INVOKE", remap = true,
            target = "Lorg/cyclops/cyclopscore/inventory/SimpleInventory;setItem(ILnet/minecraft/world/item/ItemStack;)V"))
    private void auram$written(SimpleInventory inventory, int slot, ItemStack result, Operation<Void> original) {
        var menu = (ContainerLogicProgrammerBase) (Object) this;
        var before = inventory.getItem(slot);
        original.call(inventory, slot, result);
        IntegratorNetwork.card(menu.getPlayerIInventory().player, before, inventory.getItem(slot));
    }
}
