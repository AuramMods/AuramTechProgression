package art.arcane.auramtechprogression.compat.networking;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageCells;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.me.cells.BasicCellInventory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

final class ColdStorage {
    private static BasicCellInventory cell(ItemStack stack) {
        return stack.getCount() == 1 && StorageCells.getCellInventory(stack, null) instanceof BasicCellInventory basic ? basic : null;
    }

    static void hand(ServerPlayer player, int rank) {
        var from = player.getMainHandItem().copy();
        var to = player.getOffhandItem().copy();
        var source = cell(from);
        var spare = cell(to);
        if (source == null || spare == null) {
            NetworkingTools.say(player, "Hold two standard storage cells.");
            return;
        }
        boolean commit = rank >= 2 && spare.isPreformatted();
        var actor = IActionSource.ofPlayer(player);
        long moved = 0;
        for (var entry : source.getAvailableStacks()) {
            var key = entry.getKey();
            if (commit && !selected(spare, key)) continue;
            long sent = spare.insert(key, entry.getLongValue(), Actionable.MODULATE, actor);
            if (sent < entry.getLongValue()) {
                NetworkingTools.say(player, "Won’t fit: " + (entry.getLongValue() - sent) + " " + key.getDisplayName().getString());
            }
            if (sent > 0 && source.extract(key, sent, Actionable.MODULATE, actor) != sent) return;
            moved += sent;
        }
        if (commit && moved > 0) {
            source.persist();
            spare.persist();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, from);
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, to);
        }
        NetworkingTools.say(player, (commit ? "Moved: " : "Preview only. Fits: ") + moved);
    }

    private static boolean selected(BasicCellInventory cell, AEKey key) {
        var config = cell.getConfigInventory();
        for (int slot = 0; slot < config.size(); slot++) if (key.equals(config.getKey(slot))) return true;
        return false;
    }

    static void drive(ServerPlayer player, DriveBlockEntity drive) {
        var first = cell(player.getOffhandItem());
        var node = drive.getMainNode();
        if (first == null || !node.isActive() || NetworkingProgress.owner(node.getNode()) != player) {
            NetworkingTools.say(player, "Hold a spare cell in your off hand at your powered drive.");
            return;
        }
        if (PriorityFreight.reserved(node.getGrid())) {
            NetworkingTools.say(player, "Release the grid’s freight before emptying this drive.");
            return;
        }
        List<BasicCellInventory> spares = new ArrayList<>();
        spares.add(first);
        for (int slot = 0; slot < 9; slot++) {
            var next = cell(player.getInventory().getItem(slot));
            if (next != null && next.getStoredItemCount() == 0) spares.add(next);
        }
        long total = 0;
        for (int slot = 0; slot < drive.getCellCount(); slot++) {
            if (!(drive.getOriginalCellInventory(slot) instanceof BasicCellInventory source)) continue;
            total += drain(player, drive.getCellInventory(slot), spares);
            source.persist();
        }
        spares.forEach(BasicCellInventory::persist);
        node.getGrid().getStorageService().invalidateCache();
        drive.setChanged();
        player.getInventory().setChanged();
        NetworkingTools.say(player, "Moved " + total + " into spares. Anything that did not fit stayed in the drive.");
    }

    private static long drain(ServerPlayer player, MEStorage source, List<BasicCellInventory> spares) {
        var actor = IActionSource.ofPlayer(player);
        long moved = 0;
        for (var entry : source.getAvailableStacks()) {
            var key = entry.getKey();
            long remaining = entry.getLongValue();
            for (var spare : spares) {
                long space = spare.insert(key, remaining, Actionable.SIMULATE, actor);
                if (space == 0) continue;
                long taken = source.extract(key, space, Actionable.MODULATE, actor);
                long sent = spare.insert(key, taken, Actionable.MODULATE, actor);
                if (sent < taken) source.insert(key, taken - sent, Actionable.MODULATE, actor);
                moved += sent;
                remaining -= sent;
                if (remaining == 0) break;
            }
        }
        return moved;
    }
}
