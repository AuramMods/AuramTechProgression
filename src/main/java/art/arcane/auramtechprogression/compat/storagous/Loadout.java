package art.arcane.auramtechprogression.compat.storagous;

import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.network.security.Permission;
import com.refinedmods.refinedstorage.api.util.Action;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.Perk.DISK;
import static art.arcane.auramtechprogression.compat.storagous.FieldKit.tell;

final class Loadout {
    private static final String KEY = "auram.storagous.loadout";

    void use(ServerPlayer player, INetwork network, Direction face) {
        var inventory = player.getInventory();
        int rank = StoragousAdaptations.rank(player, DISK);
        var root = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (face == Direction.UP) {
            var template = new ListTag();
            for (int slot = 0; slot < 40; slot++) {
                var held = inventory.getItem(slot);
                if (slot >= 9 && (rank < 2 || slot < 36 && !held.isEdible() && !held.getCapability(ForgeCapabilities.ENERGY).isPresent())) continue;
                var entry = held.save(new CompoundTag());
                entry.putInt("Slot", slot);
                template.add(entry);
            }
            root.put(KEY, template);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, root);
            tell(player, "Saved " + template.size() + " slots.");
            return;
        }
        if (!root.contains(KEY)) { tell(player, "Save a loadout on top first."); return; }
        if (!FieldKit.access(player, network, Permission.EXTRACT, Permission.INSERT)) return;
        var wanted = new LinkedHashMap<Integer, ItemStack>();
        for (var element : root.getList(KEY, 10)) {
            var entry = (CompoundTag) element;
            int slot = entry.getInt("Slot");
            if (slot < 0 || slot >= (rank >= 2 ? 40 : 9)) continue;
            var current = inventory.getItem(slot);
            var target = ItemStack.of(entry);
            if (ItemStack.matches(current, target)) continue;
            if (slot >= 36 && EnchantmentHelper.hasBindingCurse(current)) { tell(player, "Remove bound armor first."); return; }
            wanted.put(slot, target);
        }
        var needs = new ArrayList<ItemStack>();
        for (var target : wanted.values()) {
            if (target.isEmpty()) continue;
            var combined = needs.stream().filter(stack -> ItemStack.isSameItemSameTags(stack, target)).findFirst();
            if (combined.isPresent()) combined.get().grow(target.getCount());
            else needs.add(target.copy());
        }
        if (face == Direction.DOWN && (rank < 3 || !FieldKit.access(player, network, Permission.AUTOCRAFTING))) return;
        for (var target : needs) {
            int missing = target.getCount() - network.extractItem(target, target.getCount(), Action.SIMULATE).getCount();
            if (missing <= 0) continue;
            if (face != Direction.DOWN) { tell(player, "Missing " + missing + " × " + target.getHoverName().getString()); return; }
            var task = network.getCraftingManager().request(player.getUUID(), target.copyWithCount(1), missing);
            tell(player, (task == null ? "Cannot start: " : "Requested: ") + missing + " × " + target.getHoverName().getString());
        }
        if (face == Direction.DOWN) return;
        var displaced = new ArrayList<ItemStack>();
        for (int slot : wanted.keySet()) {
            var stack = inventory.getItem(slot);
            if (!stack.isEmpty()) displaced.add(stack);
        }
        int outgoing = displaced.stream().mapToInt(ItemStack::getCount).sum();
        for (var stack : displaced) {
            if (!network.insertItem(stack, outgoing, Action.SIMULATE).isEmpty()) {
                tell(player, "Make space for " + outgoing + " outgoing items on the Grid first.");
                return;
            }
        }
        var extracted = new LinkedHashMap<Integer, ItemStack>();
        for (var entry : wanted.entrySet()) {
            var target = entry.getValue();
            var received = target.isEmpty() ? ItemStack.EMPTY : network.extractItem(target, target.getCount(), Action.PERFORM);
            extracted.put(entry.getKey(), received);
            if (!ItemStack.matches(received, target)) {
                for (var stack : extracted.values()) deposit(player, network, stack);
                tell(player, "Stock changed. Loadout canceled.");
                return;
            }
        }
        for (Map.Entry<Integer, ItemStack> entry : extracted.entrySet()) {
            inventory.setItem(entry.getKey(), entry.getValue());
        }
        for (var stack : displaced) deposit(player, network, stack);
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
        tell(player, "Exchanged " + extracted.size() + " slots.");
    }

    private static void deposit(ServerPlayer player, INetwork network, ItemStack stack) {
        if (stack.isEmpty()) return;
        var rest = network.insertItem(stack, stack.getCount(), Action.PERFORM);
        if (!rest.isEmpty()) {
            player.getInventory().placeItemBackInInventory(rest);
            tell(player, "Grid full. Check your inventory and feet for excess supplies.");
        }
    }
}
