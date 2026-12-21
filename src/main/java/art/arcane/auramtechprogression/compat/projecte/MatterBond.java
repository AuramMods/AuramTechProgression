package art.arcane.auramtechprogression.compat.projecte;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.ExplosionEvent;

import java.math.BigInteger;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.projecte.Alchemy.tell;
import static art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations.Perk.LEDGER;

final class MatterBond {
    private static final String KEY = "bond";
    private static final Map<ServerPlayer, Selection> SELECTIONS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Set<Long>> BLASTS = new WeakHashMap<>();
    private record Selection(String world, int mode, BlockPos start, long expires, CompoundTag quote) {}

    private MatterBond() {}

    private static String world(ServerPlayer player) {
        return player.level().dimension().location().toString();
    }

    private static Selection take(ServerPlayer player, int mode) {
        var selection = SELECTIONS.remove(player);
        return selection != null && selection.mode == mode && selection.world.equals(world(player))
                && selection.expires >= player.level().getGameTime() ? selection : null;
    }

    static void select(ServerPlayer player, BlockPos pos, int mode) {
        var selection = take(player, mode);
        long expires = player.level().getGameTime() + 600;
        if (mode > 1 && (selection == null || selection.quote != null)) {
            SELECTIONS.put(player, new Selection(world(player), mode, pos.immutable(), expires, null));
            tell(player, "Sneak-use the same item on the opposite corner within 30s.");
            return;
        }
        var start = mode == 1 ? pos : selection.start;
        if (start.distSqr(pos) > 32 * 32 || mode == 2 && start.getX() != pos.getX() && start.getZ() != pos.getZ()) {
            tell(player, "Choose a vertical wall or a smaller room.");
            return;
        }
        var cells = new ListTag();
        long total = 0;
        int visited = 0;
        for (var point : BlockPos.betweenClosed(start, pos)) {
            if (++visited > 512 || !EquivalenceAdaptations.permits(player, LEDGER, mode, point, true)) {
                tell(player, "Select up to 512 accessible spaces within 32 blocks.");
                return;
            }
            var state = player.level().getBlockState(point);
            if (state.isAir()) continue;
            long cost = Alchemy.price(player, new ItemStack(state.getBlock()));
            if (cost <= 0 || !Alchemy.ordinary(state) || cells.size() >= 128 || cost > Long.MAX_VALUE - total) {
                tell(player, "Select at most 128 learned, priced, ordinary blocks. Check " + point.toShortString());
                return;
            }
            var cell = new CompoundTag();
            cell.putLong("pos", point.asLong());
            cell.put("state", NbtUtils.writeBlockState(state));
            cell.putLong("price", cost);
            cells.add(cell);
            total += cost;
        }
        if (cells.isEmpty()) return;
        var quote = new CompoundTag();
        quote.putString("world", world(player));
        quote.putInt("mode", mode);
        quote.put("blocks", cells);
        quote.putLong("reserved", total);
        SELECTIONS.put(player, new Selection(world(player), mode, start, expires, quote));
        tell(player, "Reserve " + Alchemy.emc(total) + " for " + cells.size() + " blocks? Use in air within 30s to confirm.");
    }

    private static BlockState state(CompoundTag cell) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), cell.getCompound("state"));
    }

    private static ListTag cells(CompoundTag bond) {
        return bond.getList("blocks", Tag.TAG_COMPOUND);
    }

    static void confirm(ServerPlayer player, int mode) {
        var account = Alchemy.account(player);
        if (account == null) return;
        var active = EquivalenceProgress.state(player).getCompound(KEY);
        var selection = take(player, mode);
        if (player.isShiftKeyDown()) {
            SELECTIONS.remove(player);
            if (!active.isEmpty()) {
                long refund = active.getLong("reserved");
                EquivalenceProgress.save(player, data -> data.remove(KEY));
                account.setEmc(account.getEmc().add(BigInteger.valueOf(refund)));
                account.syncEmc(player);
                tell(player, "Released " + Alchemy.emc(refund));
            }
            return;
        }
        if (!active.isEmpty()) {
            if (mode == 3 && selection == null) restore(player, active, null);
            else tell(player, "Sneak-use in air to release your previous bond first.");
            return;
        }
        if (selection == null || selection.quote == null) return;
        var quote = selection.quote;
        var cost = BigInteger.valueOf(quote.getLong("reserved"));
        if (account.getEmc().compareTo(cost) < 0) {
            tell(player, "Not enough personal EMC.");
            return;
        }
        for (var tag : cells(quote)) {
            var cell = (CompoundTag) tag;
            var pos = BlockPos.of(cell.getLong("pos"));
            var state = state(cell);
            if (!EquivalenceAdaptations.permits(player, LEDGER, mode, pos, true) || player.level().getBlockState(pos) != state
                    || Alchemy.price(player, new ItemStack(state.getBlock())) != cell.getLong("price")) {
                tell(player, "The quote changed. Select again.");
                return;
            }
        }
        account.setEmc(account.getEmc().subtract(cost));
        EquivalenceProgress.save(player, data -> data.put(KEY, quote));
        account.syncEmc(player);
        tell(player, "Bond active within 32 blocks. Each block is covered once.");
    }

    static void blast(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getAffectedBlocks().isEmpty()) return;
        Set<BlockPos> affected = new HashSet<>(event.getAffectedBlocks());
        for (var player : level.players()) {
            var bond = EquivalenceProgress.state(player).getCompound(KEY);
            if (!world(player).equals(bond.getString("world"))) continue;
            for (var tag : cells(bond)) {
                var cell = (CompoundTag) tag;
                var pos = BlockPos.of(cell.getLong("pos"));
                if (affected.contains(pos) && level.hasChunkAt(pos) && level.getBlockState(pos) == state(cell)) {
                    BLASTS.computeIfAbsent(player, ignored -> new HashSet<>()).add(pos.asLong());
                }
            }
        }
    }

    static void restoreBlast(ServerPlayer player) {
        var damage = BLASTS.remove(player);
        if (damage != null) restore(player, EquivalenceProgress.state(player).getCompound(KEY), damage);
    }

    private static void restore(ServerPlayer player, CompoundTag bond, Set<Long> damage) {
        if (!world(player).equals(bond.getString("world"))) return;
        var cells = cells(bond);
        int mode = damage == null ? 3 : bond.getInt("mode");
        int rebuilt = 0;
        for (int index = cells.size() - 1; index >= 0; index--) {
            var cell = cells.getCompound(index);
            var pos = BlockPos.of(cell.getLong("pos"));
            if (damage != null && !damage.contains(pos.asLong()) || !EquivalenceAdaptations.permits(player, LEDGER, mode, pos, true)) continue;
            var before = player.level().getBlockState(pos);
            if (!before.isAir()) continue;
            var target = state(cell);
            long price = cell.getLong("price");
            if (Alchemy.replace(player, pos, before, target, () -> {
                if (price <= 0 || Alchemy.price(player, new ItemStack(target.getBlock())) != price
                        || bond.getLong("reserved") < price || EquivalenceProgress.state(player).get(KEY) != bond) return false;
                bond.putLong("reserved", bond.getLong("reserved") - price);
                cells.remove(cell);
                return true;
            })) rebuilt++;
        }
        if (cells.isEmpty()) EquivalenceProgress.save(player, data -> data.remove(KEY));
        tell(player, "Rebuilt " + rebuilt + ". Reserved: " + Alchemy.emc(bond.getLong("reserved")));
    }
}
