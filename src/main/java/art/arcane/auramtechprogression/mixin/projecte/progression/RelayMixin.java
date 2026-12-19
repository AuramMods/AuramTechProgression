package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import moze_intel.projecte.api.capabilities.block_entity.IEmcStorage.EmcAction;
import moze_intel.projecte.api.capabilities.item.IItemEmcHolder;
import moze_intel.projecte.gameObjs.block_entities.RelayMK1BlockEntity;
import moze_intel.projecte.gameObjs.items.KleinStar;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RelayMK1BlockEntity.class)
abstract class RelayMixin {
    @WrapOperation(method = "lambda$tickServer$0", remap = false, at = @At(value = "INVOKE", remap = false, target =
            "Lmoze_intel/projecte/api/capabilities/item/IItemEmcHolder;insertEmc(Lnet/minecraft/world/item/ItemStack;JLmoze_intel/projecte/api/capabilities/block_entity/IEmcStorage$EmcAction;)J"))
    private static long auram$chargeKlein(IItemEmcHolder holder, ItemStack stack, long amount, EmcAction action,
                                       Operation<Long> original, ItemStack charging, RelayMK1BlockEntity machine) {
        if (!(stack.getItem() instanceof KleinStar) || !action.execute()) return original.call(holder, stack, amount, action);
        var owner = EquivalenceProgress.owner(machine);
        int bonus = EquivalenceAdaptations.benefit(owner, EquivalenceAdaptations.Perk.KLEIN);
        long limit = bonus == 0 ? amount : Math.min(machine.getStoredEmc(), amount + amount * bonus / 100);
        long inserted = original.call(holder, stack, limit, action);
        if (inserted > 0) EquivalenceProgress.work(owner, "relay/charge_klein", 11, "relay", 1, 12);
        return inserted;
    }
}
