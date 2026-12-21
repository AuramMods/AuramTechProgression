package art.arcane.auramtechprogression.compat.projecte;

import moze_intel.projecte.api.capabilities.PECapabilities;
import moze_intel.projecte.gameObjs.items.RepairTalisman;
import moze_intel.projecte.utils.ItemHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.WeakHashMap;

public final class LastThread {
    private static final Map<ServerPlayer, Pair> MENDING = new WeakHashMap<>();
    private record Pair(ItemStack original, ItemStack spare) {}

    private LastThread() {}

    public static boolean catchTool(ServerPlayer player, ItemStack tool) {
        if (player.getMainHandItem() != tool || !player.server.isSameThread() || tool.getMaxDamage() < 2
                || tool.getCapability(PECapabilities.MODE_CHANGER_ITEM_CAPABILITY).isPresent()
                || !ItemHelper.isRepairableDamagedItem(tool)) return false;
        var inventory = player.getInventory();
        if (!(player.getOffhandItem().getItem() instanceof RepairTalisman)
                && inventory.items.stream().noneMatch(stack -> stack.getItem() instanceof RepairTalisman)) return false;
        int rank = EquivalenceAdaptations.rank(player, EquivalenceAdaptations.Perk.REPAIR);
        if (rank < 1) return false;
        int destination = inventory.getFreeSlot();
        var pair = MENDING.remove(player);
        if (rank >= 2) {
            for (int slot = 0; slot < inventory.items.size(); slot++) {
                var spare = inventory.getItem(slot);
                if (spare == tool || !spare.is(tool.getItem()) || spare.getMaxDamage() - spare.getDamageValue() < 2) continue;
                if (rank == 3 && pair != null && pair.spare == tool && pair.original == spare && !spare.isDamaged()) {
                    destination = slot;
                    break;
                }
                if (destination < 0 || inventory.getItem(destination).isEmpty()) destination = slot;
            }
        }
        if (destination < 0) return false;
        var spare = inventory.getItem(destination);
        tool.setDamageValue(tool.getMaxDamage() - 1);
        inventory.setItem(destination, tool);
        inventory.setItem(inventory.selected, spare);
        if (!spare.isEmpty()) MENDING.put(player, new Pair(tool, spare));
        Alchemy.tell(player, "Last Thread caught your tool. Let the talisman repair it before using it again.");
        return true;
    }
}
