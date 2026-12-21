package art.arcane.auramtechprogression.compat.accounting;

import com.tom.storagemod.block.InventoryCableConnectorBlock;
import com.tom.storagemod.tile.AbstractInventoryCableConnectorBlockEntity;
import com.tom.storagemod.tile.InventoryConnectorBlockEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.*;
import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.Perk.SURVEY;
import static art.arcane.auramtechprogression.compat.accounting.Stockroom.*;
import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;

final class NetworkSurvey {
    private record Pending(InventoryConnectorBlockEntity network, Bin source, Bin destination, ItemStack stock, long until) {}
    private Pending pending;
    private Bin destination;

    void mark(ServerPlayer player, BlockEntity tile) {
        destination = container(player, tile, SURVEY, 3, true);
        pending = null;
        if (destination != null) tell(player, "Survey destination: " + destination.at());
    }

    void scan(ServerPlayer player, InventoryConnectorBlockEntity network, ItemStack sample, boolean queue) {
        int required = queue ? 3 : 1;
        if (!allowed(player, network, SURVEY, required, queue) || sample.isEmpty()) return;
        var pos = network.getBlockPos();
        var bins = bins(player, pos, network.getInventory().orElse(null), SURVEY, required, queue);
        if (queue && (destination == null || bins.stream().noneMatch(bin -> bin.raw() == destination.raw()))) {
            tell(player, "Mark a chest on this network with a compass first.");
            return;
        }
        int free = 0;
        int total = 0;
        int lit = 0;
        for (var bin : bins) {
            int quantity = count(bin.route(), sample);
            total += quantity;
            for (int slot = 0; slot < bin.route().getSlots(); slot++) {
                if (bin.raw().getStackInSlot(slot).isEmpty() && !bin.route().insertItem(slot, sample.copyWithCount(1), true).isEmpty()) continue;
                if (bin.raw().getStackInSlot(slot).isEmpty()) free++;
            }
            if (quantity > 0 && lit++ < 32) light(player, bin, false);
        }
        tell(player, sample.getHoverName().getString() + ": " + total + " available, " + free + " free slots.");
        if (rank(player, SURVEY) < 2) return;
        int ends = 0;
        for (var tile : nearby(player, pos, 16)) {
            if (!(tile instanceof AbstractInventoryCableConnectorBlockEntity) || !allowed(player, tile, SURVEY, 2, false)) continue;
            if (++ends > 64) break;
            var direction = tile.getBlockState().getValue(InventoryCableConnectorBlock.FACING);
            var at = tile.getBlockPos().relative(direction);
            if (!permits(player, SURVEY, 2, at, false)) continue;
            var box = container(player, player.level().getBlockEntity(at), SURVEY, required == 3 ? 3 : 2, queue);
            if (box == null || box.tile().saveWithoutMetadata().contains("LootTable")) continue;
            int physical = count(box.raw(), sample);
            var route = bins.stream().filter(bin -> bin.raw() == box.raw()).findFirst().orElse(null);
            int hidden = physical - (route == null ? 0 : count(route.route(), sample));
            if (hidden <= 0) continue;
            light(player, box, true);
            tell(player, hidden + (route == null ? " off network at " : " filtered at ") + box.at());
            if (queue && destination.raw() != box.raw()) {
                pending = new Pending(network, box, destination, sample.copyWithCount(Math.min(hidden, sample.getMaxStackSize())),
                        player.level().getGameTime() + 1200);
                tell(player, "Waiting up to one minute to move " + pending.stock.getCount() + " to " + destination.at());
                return;
            }
        }
    }

    private static void light(ServerPlayer player, Bin bin, boolean stranded) {
        var pos = bin.tile().getBlockPos();
        player.serverLevel().sendParticles(player, stranded ? ParticleTypes.FLAME : ParticleTypes.END_ROD, true,
                pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5, 14, .3, .2, .3, .01);
    }

    void tick(ServerPlayer player) {
        if (pending == null) return;
        var job = pending;
        if (job.until < player.level().getGameTime() || !allowed(player, job.network, SURVEY, 3, true)
                || !allowed(player, job.source.tile(), SURVEY, 3, true) || !allowed(player, job.destination.tile(), SURVEY, 3, true)) {
            pending = null;
            return;
        }
        var bins = bins(player, job.network.getBlockPos(), job.network.getInventory().orElse(null), SURVEY, 3, true);
        var from = bins.stream().filter(bin -> bin.raw() == job.source.raw()).findFirst().orElse(null);
        var to = bins.stream().filter(bin -> bin.raw() == job.destination.raw()).findFirst().orElse(null);
        if (from == null || to == null) return;
        if (move(player, pick(List.of(from), job.stock), job.stock, to.route())) {
            pending = null;
            tell(player, "Route open. Delivered " + job.stock.getCount() + " to " + to.at());
        }
    }
}
