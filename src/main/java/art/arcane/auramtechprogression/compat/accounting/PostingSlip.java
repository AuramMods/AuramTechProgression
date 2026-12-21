package art.arcane.auramtechprogression.compat.accounting;

import com.tom.storagemod.tile.StorageTerminalBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.Perk.POST;
import static art.arcane.auramtechprogression.compat.accounting.Stockroom.*;
import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;

public final class PostingSlip {
    private record Row(Bin bin, int slot, int amount, int after) {}
    private final ServerPlayer player;
    private final StorageTerminalBlockEntity desk;
    private final ItemStack sample;
    private final List<Row> snapshot = new ArrayList<>();

    private PostingSlip(ServerPlayer player, StorageTerminalBlockEntity desk, ItemStack sample, List<Bin> bins) {
        this.player = player;
        this.desk = desk;
        this.sample = sample.copy();
        for (var bin : bins) {
            for (int slot = 0; slot < bin.raw().getSlots(); slot++) {
                var stack = bin.raw().getStackInSlot(slot);
                if (stack.isEmpty() || ItemStack.isSameItemSameTags(sample, stack)) snapshot.add(new Row(bin, slot, stack.getCount(), 0));
            }
        }
    }

    public static PostingSlip before(Player user, StorageTerminalBlockEntity desk, ItemStack sample) {
        if (!(user instanceof ServerPlayer player) || sample.isEmpty()) return null;
        var storage = terminal(player, desk, POST, 1, false);
        if (storage == null) return null;
        return new PostingSlip(player, desk, sample, bins(player, desk.getBlockPos(), storage, POST, 1, false));
    }

    public void commit(int moved) {
        if (moved <= 0) return;
        var field = AccountingField.session(player);
        field.receipt = null;
        var rows = new ArrayList<Row>();
        var locations = new StringJoiner("; ");
        int accounted = 0;
        for (var prior : snapshot) {
            var stack = prior.bin.raw().getStackInSlot(prior.slot);
            int amount = stack.getCount() - prior.amount;
            if (amount <= 0 || !ItemStack.isSameItemSameTags(sample, stack)) continue;
            accounted += amount;
            rows.add(new Row(prior.bin, prior.slot, amount, stack.getCount()));
            locations.add(amount + " at " + prior.bin.at());
        }
        if (accounted != moved) {
            tell(player, "Posted " + moved + " " + sample.getHoverName().getString() + ". No complete chest receipt for this route.");
            return;
        }
        field.receipt = new Receipt(desk, sample.copyWithCount(moved), rows);
        tell(player, "Posted " + moved + " " + sample.getHoverName().getString() + ": " + locations);
    }

    record Receipt(StorageTerminalBlockEntity desk, ItemStack stock, List<Row> rows) {
        boolean deliver(ServerPlayer player, BlockEntity destination) {
            boolean undo = destination == desk;
            int required = undo ? 2 : 3;
            var storage = terminal(player, desk, POST, required, true);
            if (storage == null) return false;
            var target = undo ? null : container(player, destination, POST, required, true);
            if (!undo && target == null) return false;
            var bins = bins(player, desk.getBlockPos(), storage, POST, required, true);
            var picks = new ArrayList<Pick>();
            for (var row : rows) {
                var current = bins.stream().filter(bin -> bin.raw() == row.bin.raw()).findFirst().orElse(null);
                if (current == null || current.raw().getStackInSlot(row.slot).getCount() != row.after
                        || target != null && current.raw() == target.raw()) return false;
                picks.add(new Pick(current, row.slot, row.amount));
            }
            return move(player, picks, stock, undo ? new PlayerMainInvWrapper(player.getInventory()) : target.route());
        }
    }
}
