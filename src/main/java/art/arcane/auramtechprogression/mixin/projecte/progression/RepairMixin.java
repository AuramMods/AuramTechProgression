package art.arcane.auramtechprogression.mixin.projecte.progression;

import art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import moze_intel.projecte.gameObjs.items.RepairTalisman;
import moze_intel.projecte.utils.PlayerHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(RepairTalisman.class)
abstract class RepairMixin {
    @WrapMethod(method = "repairAllItems(Lnet/minecraft/world/entity/player/Player;)V", remap = false)
    private static void auram$paidRepair(Player actor, Operation<Void> original) {
        if (!(actor instanceof ServerPlayer player) || !EquivalenceProgress.eligible(player)) {
            original.call(actor);
            return;
        }
        Map<ItemStack, Integer> damage = new IdentityHashMap<>();
        player.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(inv -> auram$recordDamage(inv, damage));
        auram$recordDamage(PlayerHelper.getCurios(player), damage);
        original.call(actor);
        int bonus = EquivalenceAdaptations.benefit(player, EquivalenceAdaptations.Perk.REPAIR);
        boolean repaired = false;
        for (var entry : damage.entrySet()) {
            var stack = entry.getKey();
            if (stack.getDamageValue() >= entry.getValue()) continue;
            repaired = true;
            if (bonus > 0) stack.setDamageValue(Math.max(0, stack.getDamageValue() - bonus));
        }
        if (repaired) EquivalenceProgress.work(player, "repair/action", 10, "repair", 1, 10);
    }

    @Unique
    private static void auram$recordDamage(IItemHandler inventory, Map<ItemStack, Integer> damage) {
        if (inventory == null) return;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            var stack = inventory.getStackInSlot(slot);
            if (stack.isDamaged()) damage.put(stack, stack.getDamageValue());
        }
    }
}
