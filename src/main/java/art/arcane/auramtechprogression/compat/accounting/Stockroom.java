package art.arcane.auramtechprogression.compat.accounting;

import art.arcane.auramtechprogression.mixin.tomsstorage.progression.FilterAccess;
import art.arcane.auramtechprogression.mixin.tomsstorage.progression.TerminalAccess;
import com.tom.storagemod.block.AbstractStorageTerminalBlock;
import com.tom.storagemod.block.IInventoryCable;
import com.tom.storagemod.tile.InventoryConnectorBlockEntity;
import com.tom.storagemod.tile.StorageTerminalBlockEntity;
import com.tom.storagemod.util.IProxy;
import com.tom.storagemod.util.MultiItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.InvWrapper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.*;

final class Stockroom {
    record Bin(BlockEntity tile, IItemHandler raw, IItemHandler route) {
        String at() { return tile.getBlockPos().toShortString(); }
    }

    static boolean allowed(ServerPlayer player, BlockEntity tile, Perk perk, int required, boolean edit) {
        return tile != null && !tile.isRemoved() && tile.getLevel() == player.level()
                && permits(player, perk, required, tile.getBlockPos(), edit)
                && player.level().getBlockEntity(tile.getBlockPos()) == tile;
    }

    static IItemHandler handler(BlockEntity tile, Direction face) {
        return tile == null ? null : tile.getCapability(ForgeCapabilities.ITEM_HANDLER, face).orElse(null);
    }

    static boolean connected(ServerPlayer player, BlockPos device, BlockPos input, IItemHandler network, Perk perk, int required) {
        var visited = new HashSet<BlockPos>();
        var path = new ArrayDeque<BlockPos>();
        visited.add(device);
        path.add(input);
        while (!path.isEmpty() && visited.size() <= 128) {
            var pos = path.removeLast();
            if (!visited.add(pos) || !permits(player, perk, required, pos, true)) continue;
            var state = player.level().getBlockState(pos);
            if (!(state.getBlock() instanceof IInventoryCable cable)) continue;
            if (player.level().getBlockEntity(pos) instanceof InventoryConnectorBlockEntity connector)
                return connector.getInventory().orElse(null) == network;
            path.addAll(cable.next(player.level(), state, pos));
        }
        return false;
    }

    static IItemHandler terminal(ServerPlayer player, StorageTerminalBlockEntity desk, Perk perk, int required, boolean edit) {
        if (!allowed(player, desk, perk, required, edit) || !desk.canInteractWith(player)) return null;
        var state = desk.getBlockState();
        var facing = switch (state.getValue(AbstractStorageTerminalBlock.TERMINAL_POS)) {
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            default -> state.getValue(AbstractStorageTerminalBlock.FACING);
        };
        var pos = desk.getBlockPos().relative(facing);
        if (!permits(player, perk, required, pos, edit)) return null;
        var endpoint = player.level().getBlockEntity(pos);
        var current = handler(endpoint, facing.getOpposite());
        return perk == Perk.WATCH || current == ((TerminalAccess) desk).auram$storage() ? current : null;
    }

    static List<BlockEntity> nearby(ServerPlayer player, BlockPos center, int radius) {
        var result = new ArrayList<BlockEntity>();
        var chunks = player.serverLevel().getChunkSource();
        int visited = 0;
        for (int chunkX = (center.getX() - radius) >> 4; chunkX <= (center.getX() + radius) >> 4; chunkX++) {
            for (int chunkZ = (center.getZ() - radius) >> 4; chunkZ <= (center.getZ() + radius) >> 4; chunkZ++) {
                var chunk = chunks.getChunkNow(chunkX, chunkZ);
                if (chunk == null) continue;
                for (var tile : chunk.getBlockEntities().values()) {
                    if (++visited > 2048) return result;
                    if (tile.getBlockPos().closerThan(center, radius + 1)) result.add(tile);
                }
            }
        }
        return result;
    }

    static Bin container(ServerPlayer player, BlockEntity tile, Perk perk, int required, boolean edit) {
        if (!(tile instanceof BaseContainerBlockEntity box) || !allowed(player, tile, perk, required, edit) || !box.canOpen(player)) return null;
        var state = tile.getBlockState();
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            var other = tile.getBlockPos().relative(ChestBlock.getConnectedDirection(state));
            if (!permits(player, perk, required, other, edit) || !(player.level().getBlockEntity(other) instanceof BaseContainerBlockEntity half)
                    || !half.canOpen(player)) return null;
        }
        var raw = handler(tile, null);
        return raw instanceof InvWrapper && raw.getSlots() <= 256 ? new Bin(tile, raw, raw) : null;
    }

    static List<Bin> bins(ServerPlayer player, BlockPos center, IItemHandler storage, Perk perk, int required, boolean edit) {
        var bins = new ArrayList<Bin>();
        var routes = new ArrayList<IItemHandler>();
        var seen = new IdentityHashMap<IItemHandler, Boolean>();
        routes.add(storage);
        List<BlockEntity> nearby = null;
        int slots = 0;
        for (int index = 0; index < routes.size() && index < 128; index++) {
            var route = routes.get(index);
            if (route == null || seen.put(route, true) != null) continue;
            if (route instanceof IProxy proxy) {
                routes.add(proxy.get());
                continue;
            }
            if (route instanceof MultiItemHandler network) {
                for (var child : network.getHandlers()) {
                    if (routes.size() >= 128) break;
                    routes.add(child.orElse(null));
                }
                continue;
            }
            var raw = route instanceof FilterAccess filter ? filter.auram$parent() : route;
            if (!(raw instanceof InvWrapper wrapper)) continue;
            BlockEntity tile = null;
            if (wrapper.getInv() instanceof BlockEntity single) tile = single;
            if (wrapper.getInv() instanceof CompoundContainer pair) {
                if (nearby == null) nearby = nearby(player, center, 24);
                for (var candidate : nearby) {
                    if (!(candidate instanceof BaseContainerBlockEntity half) || !pair.contains(half)) continue;
                    var checked = container(player, half, perk, required, edit);
                    if (checked != null && checked.raw == raw) {
                        tile = half;
                        break;
                    }
                }
            }
            var bin = container(player, tile, perk, required, edit);
            if (bin == null || bin.raw != raw || bins.stream().anyMatch(existing -> existing.raw == raw)) continue;
            if ((slots += raw.getSlots()) > 2048) break;
            bins.add(new Bin(tile, raw, route));
        }
        return bins;
    }

    static int count(IItemHandler handler, ItemStack sample) {
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            var stack = handler.getStackInSlot(slot);
            if (ItemStack.isSameItemSameTags(sample, stack)) count += stack.getCount();
        }
        return count;
    }

    record Pick(Bin source, int slot, int amount) {}

    static List<Pick> pick(List<Bin> bins, ItemStack wanted) {
        List<Pick> picks = new ArrayList<>();
        int remaining = wanted.getCount();
        for (var bin : bins) {
            for (int slot = 0; slot < bin.route.getSlots() && remaining > 0; slot++) {
                var stack = bin.route.getStackInSlot(slot);
                if (!ItemStack.isSameItemSameTags(stack, wanted)) continue;
                int amount = Math.min(remaining, stack.getCount());
                picks.add(new Pick(bin, slot, amount));
                remaining -= amount;
            }
            if (remaining == 0) return picks;
        }
        return List.of();
    }

    static boolean move(ServerPlayer player, List<Pick> picks, ItemStack wanted, IItemHandler output) {
        if (picks.isEmpty() || output == null || wanted.isEmpty() || wanted.getCount() > wanted.getMaxStackSize()
                || !ItemHandlerHelper.insertItemStacked(output, wanted.copy(), true).isEmpty()) return false;
        int total = 0;
        for (var pick : picks) {
            if (pick.source.raw == output || !ItemStack.matches(pick.source.route.extractItem(pick.slot, pick.amount, true),
                    wanted.copyWithCount(pick.amount))) return false;
            total += pick.amount;
        }
        if (total != wanted.getCount()) return false;
        int taken = 0;
        for (var pick : picks) {
            var actual = pick.source.route.extractItem(pick.slot, pick.amount, false);
            if (!ItemStack.matches(actual, wanted.copyWithCount(pick.amount))) {
                restore(player, pick, actual);
                for (int index = 0; index < taken; index++) {
                    var earlier = picks.get(index);
                    restore(player, earlier, wanted.copyWithCount(earlier.amount));
                }
                return false;
            }
            taken++;
        }
        var remainder = ItemHandlerHelper.insertItemStacked(output, wanted.copy(), false);
        boolean delivered = remainder.isEmpty();
        for (var pick : picks) {
            if (remainder.isEmpty()) break;
            restore(player, pick, remainder.split(pick.amount));
        }
        return delivered;
    }

    private static void restore(ServerPlayer player, Pick pick, ItemStack stack) {
        if (stack.isEmpty()) return;
        var left = pick.source.raw.insertItem(pick.slot, stack, false);
        if (!left.isEmpty()) player.getInventory().placeItemBackInInventory(left);
    }
}
