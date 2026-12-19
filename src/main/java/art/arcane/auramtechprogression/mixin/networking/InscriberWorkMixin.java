package art.arcane.auramtechprogression.mixin.networking;

import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.util.inv.AppEngInternalInventory;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = InscriberBlockEntity.class, remap = false)
abstract class InscriberWorkMixin {
    @ModifyVariable(method = "lambda$tickingRequest$1", at = @At("STORE"), name = "powerConsumption")
    private int networking$poweredStep(int amount) {
        var press = (InscriberBlockEntity) (Object) this;
        var player = NetworkingProgress.owner(press.getMainNode().getNode());
        int discount = NetworkingAdaptations.benefit(player, NetworkingAdaptations.Perk.INSCRIBE);
        return (int) ((amount * (100L - discount) + 99) / 100);
    }

    @WrapOperation(method = "tickingRequest", at = @At(value = "INVOKE",
            target = "Lappeng/util/inv/AppEngInternalInventory;insertItem(ILnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack networking$finishedPress(AppEngInternalInventory inventory, int slot, ItemStack output,
                                                boolean simulate, Operation<ItemStack> original) {
        ItemStack remainder = original.call(inventory, slot, output, simulate);
        if (!simulate && !output.isEmpty() && remainder.isEmpty()) {
            var press = (InscriberBlockEntity) (Object) this;
            var player = NetworkingProgress.owner(press.getMainNode().getNode());
            NetworkingProgress.work(player, "inscriber/work", 11, "inscriber", 0, 0);
            NetworkingProgress.product(player, "press", output, 7);
        }
        return remainder;
    }
}
