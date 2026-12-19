package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import moze_intel.projecte.gameObjs.container.inventory.TransmutationInventory;
import moze_intel.projecte.gameObjs.container.slots.transmutation.SlotOutput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SlotOutput.class)
abstract class OutputMixin {
    @Shadow(remap = false) @Final private TransmutationInventory inv;

    @WrapMethod(method = "remove")
    private ItemStack auram$paidPurchase(int count, Operation<ItemStack> original) {
        if (!(inv.player instanceof ServerPlayer player) || !EquivalenceProgress.eligible(player))
            return original.call(count);
        var before = inv.getAvailableEmc();
        var product = original.call(count);
        if (!product.isEmpty() && inv.getAvailableEmc().compareTo(before) < 0)
            EquivalenceProgress.work(player, "exchange/buy", 10, "buy", 1, 16);
        return product;
    }
}
