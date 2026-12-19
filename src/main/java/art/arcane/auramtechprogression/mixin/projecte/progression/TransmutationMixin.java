package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import moze_intel.projecte.gameObjs.container.TransmutationContainer;
import moze_intel.projecte.gameObjs.container.inventory.TransmutationInventory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(TransmutationContainer.class)
abstract class TransmutationMixin {
    @Shadow(remap = false) @Final public TransmutationInventory transmutationInventory;

    @WrapMethod(method = "quickMoveStack")
    private ItemStack auram$paidQuickMove(Player actor, int slot, Operation<ItemStack> original) {
        var menu = (TransmutationContainer) (Object) this;
        if (!(actor instanceof ServerPlayer player) || !EquivalenceProgress.eligible(player)
                || slot < 11 || slot >= menu.slots.size() || !menu.getSlot(slot).hasItem()) return original.call(actor, slot);
        ItemStack source = menu.getSlot(slot).getItem();
        var before = transmutationInventory.getAvailableEmc();
        var result = original.call(actor, slot);
        int change = transmutationInventory.getAvailableEmc().compareTo(before);
        if (slot > 26 && change > 0 && menu.getSlot(slot).getItem().isEmpty()) EquivalenceProgress.burned(player, source);
        else if (slot <= 26 && change < 0) EquivalenceProgress.work(player, "exchange/buy", 10, "buy", 1, 16);
        return result;
    }
}
