package art.arcane.auramtechprogression.compat.accounting;

import com.tom.storagemod.item.AdvWirelessTerminalItem;
import com.tom.storagemod.item.WirelessTerminal;
import com.tom.storagemod.tile.StorageTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.Perk.WATCH;
import static art.arcane.auramtechprogression.compat.accounting.Stockroom.*;
import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;

final class StockWatch {
    private StorageTerminalBlockEntity desk;
    private boolean bound;
    private final List<ItemStack> pins = new ArrayList<>();
    private String status = "";

    void link(StorageTerminalBlockEntity terminal, boolean advanced) {
        if (terminal != desk) pins.clear();
        desk = terminal;
        bound = advanced;
        status = "";
    }

    IItemHandler storage(ServerPlayer player, int required, boolean edit) {
        var stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof WirelessTerminal device) || bound != (device instanceof AdvWirelessTerminalItem)
                || !allowed(player, desk, WATCH, required, edit)) return null;
        var pos = desk.getBlockPos();
        if (bound) {
            var tag = stack.getTag();
            if (tag == null || !tag.contains("BindX") || tag.getInt("BindX") != pos.getX() || tag.getInt("BindY") != pos.getY()
                    || tag.getInt("BindZ") != pos.getZ() || !player.level().dimension().location().toString().equals(tag.getString("BindDim"))) return null;
        } else {
            double reach = device.getRange(player, stack);
            var eye = player.getEyePosition();
            var area = new AABB(eye, eye.add(player.getLookAngle().scale(reach)));
            if (!player.level().hasChunksAt(BlockPos.containing(area.minX, area.minY, area.minZ), BlockPos.containing(area.maxX, area.maxY, area.maxZ))
                    || !(player.pick(reach, 1, true) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !pos.equals(hit.getBlockPos())) return null;
        }
        return terminal(player, desk, WATCH, required, edit);
    }

    void refresh(ServerPlayer player) {
        status = "";
        if (pins.isEmpty() || !(player.getMainHandItem().getItem() instanceof WirelessTerminal)) return;
        var storage = storage(player, 1, false);
        if (storage == null) { status = "Out of range | "; return; }
        var bins = bins(player, desk.getBlockPos(), storage, WATCH, 1, false);
        var labels = new StringJoiner(", ");
        for (var pin : pins) {
            int stored = bins.stream().mapToInt(bin -> count(bin.route(), pin)).sum();
            labels.add(pin.getHoverName().getString() + " " + stored + (stored < pin.getCount() ? " LOW" : ""));
        }
        status = labels + " | ";
    }

    String status() { return status; }

    void use(ServerPlayer player, ItemStack sample, boolean sneak) {
        int required = !sample.isEmpty() || pins.isEmpty() ? 1 : sneak ? 3 : 2;
        var storage = storage(player, required, required > 1);
        if (storage == null) { tell(player, "Open the wireless terminal and stay in range."); return; }
        if (!sample.isEmpty()) {
            pins.removeIf(pin -> ItemStack.isSameItemSameTags(pin, sample));
            if (!sneak) {
                if (pins.size() >= 6) { tell(player, "Unpin a sample first."); return; }
                pins.add(sample.copy());
            }
        } else if (pins.isEmpty()) {
            tell(player, "Hold a sample offhand to pin a count.");
            return;
        } else if (sneak) {
            var field = AccountingField.session(player);
            if (!StockOrder.start(player, field.marked, WATCH, true, pins)) tell(player, "Mark a filtered hopper on this network first.");
        } else {
            var bins = bins(player, desk.getBlockPos(), storage, WATCH, 2, true);
            var samplePin = pins.get(pins.size() - 1);
            int stored = bins.stream().mapToInt(bin -> count(bin.route(), samplePin)).sum();
            var wanted = samplePin.copyWithCount(Math.min(stored, samplePin.getMaxStackSize()));
            if (stored == 0 || !move(player, pick(bins, wanted), wanted, new PlayerMainInvWrapper(player.getInventory())))
                tell(player, "No available stack or no room.");
        }
        refresh(player);
    }
}
