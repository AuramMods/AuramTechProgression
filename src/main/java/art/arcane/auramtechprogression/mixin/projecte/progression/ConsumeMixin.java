package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import moze_intel.projecte.gameObjs.container.inventory.TransmutationInventory;
import moze_intel.projecte.gameObjs.container.slots.transmutation.SlotConsume;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SlotConsume.class)
abstract class ConsumeMixin {
    @Shadow(remap = false) @Final private TransmutationInventory inv;

    @WrapMethod(method = "set")
    private void auram$paidBurn(ItemStack stack, Operation<Void> original) {
        if (stack.isEmpty() || !(inv.player instanceof ServerPlayer player) || !EquivalenceProgress.eligible(player)) {
            original.call(stack);
            return;
        }
        var before = inv.getAvailableEmc();
        original.call(stack);
        if (inv.getAvailableEmc().compareTo(before) > 0) EquivalenceProgress.burned(player, stack);
    }
}
