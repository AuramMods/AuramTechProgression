package art.arcane.auramtechprogression.compat.storagous;

import com.refinedmods.refinedstorage.RS;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.network.IWirelessTransmitter;
import com.refinedmods.refinedstorage.api.network.security.Permission;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.item.NetworkItem;
import com.refinedmods.refinedstorage.item.WirelessGridItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.Perk.*;
import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.rank;

final class Wireless {
    private record Signal(BlockPos nearest, double margin) {}
    private WeakReference<INetwork> selected = new WeakReference<>(null);
    private ItemStack sample = ItemStack.EMPTY;
    private boolean keep;
    private long until;
    private boolean bearing;

    private static INetwork linked(ServerPlayer player, ItemStack grid) {
        if (!(grid.getItem() instanceof WirelessGridItem) || !NetworkItem.isValid(grid)
                || NetworkItem.getDimension(grid) != player.level().dimension()) return null;
        var pos = new BlockPos(NetworkItem.getX(grid), NetworkItem.getY(grid), NetworkItem.getZ(grid));
        var node = FieldKit.node(player, pos);
        return node != null && FieldKit.access(player, node.getNetwork()) ? node.getNetwork() : null;
    }

    private static List<IWirelessTransmitter> towers(ServerPlayer player, INetwork network) {
        var towers = new ArrayList<IWirelessTransmitter>();
        int scanned = 0;
        for (var entry : network.getNodeGraph().all()) {
            if (++scanned > 8192 || towers.size() == 256) break;
            var node = entry.getNode();
            if (!(node instanceof IWirelessTransmitter tower) || !node.isActive() || tower.getDimension() != player.level().dimension()
                    || !player.level().hasChunkAt(tower.getOrigin())) continue;
            towers.add(tower);
        }
        return towers;
    }

    private static Signal signal(ServerPlayer player, INetwork network) {
        BlockPos nearest = null;
        double closest = Double.MAX_VALUE;
        double margin = -Double.MAX_VALUE;
        for (var tower : towers(player, network)) {
            var pos = tower.getOrigin();
            double distance = Vec3.atLowerCornerOf(pos).distanceTo(player.position());
            if (distance < closest) { nearest = pos; closest = distance; }
            margin = Math.max(margin, tower.getRange() - distance);
        }
        return new Signal(nearest, margin);
    }

    static boolean inRange(ServerPlayer player, INetwork network, ItemStack grid) {
        return network != null && network == linked(player, grid) && signal(player, network).margin > 0;
    }

    private static boolean charge(ItemStack grid, int cost, boolean simulate) {
        if (grid.isEmpty()) return true;
        var energy = grid.getCapability(ForgeCapabilities.ENERGY).orElse(null);
        return energy != null && energy.extractEnergy(cost, simulate) == cost;
    }

    static int insert(ItemStack grid, ItemStack stack, Function<ItemStack, ItemStack> insert) {
        int cost = Math.max(1, RS.SERVER_CONFIG.getWirelessGrid().getInsertUsage());
        if (!charge(grid, cost, true)) return 0;
        int offered = stack.getCount();
        int moved = offered - insert.apply(stack).getCount();
        if (moved > 0) charge(grid, cost, false);
        return moved;
    }

    void trail(ServerPlayer player, ItemStack tool) {
        int rank = rank(player, RANGE);
        if (tool.getItem() instanceof BlockItem && rank >= 3) {
            var network = linked(player, player.getOffhandItem());
            if (network == null) return;
            int radius = RS.SERVER_CONFIG.getWirelessTransmitter().getBaseRange();
            int added = 0;
            var origin = player.blockPosition();
            var active = towers(player, network);
            for (int index = 0; index < 48; index++) {
                double angle = index * Math.PI / 24;
                var point = Vec3.atLowerCornerOf(origin).add(Math.sin(angle) * radius, 0.5, Math.cos(angle) * radius);
                boolean covered = false;
                for (var tower : active) {
                    if (Vec3.atLowerCornerOf(tower.getOrigin()).distanceTo(point) < tower.getRange()) {
                        covered = true;
                        break;
                    }
                }
                if (!covered) added++;
                player.serverLevel().sendParticles(player, covered ? ParticleTypes.SMOKE : ParticleTypes.END_ROD, true,
                        point.x, point.y, point.z, 1, 0, 0, 0, 0);
            }
            FieldKit.tell(player, "Base radius " + radius + ": " + added + "/48 edge samples outside current coverage (white).");
        } else if (tool.is(Items.COMPASS) || tool.is(Items.FEATHER) && rank >= 2) {
            until = player.level().getGameTime() + 1200;
            bearing = tool.is(Items.FEATHER);
            tick(player);
        }
    }

    void select(ServerPlayer player, INetwork network, ItemStack held) {
        if (held.isEmpty() || ItemStack.isSameItemSameTags(sample, held)) {
            sample = ItemStack.EMPTY;
            FieldKit.tell(player, "Magnet off.");
        } else if (inRange(player, network, player.getOffhandItem())) {
            keep = held.getCount() > 1 && rank(player, BATTERY) >= 2;
            sample = held.copyWithCount(1);
            selected = new WeakReference<>(network);
            FieldKit.tell(player, "Magnet: " + sample.getHoverName().getString() + (keep ? ", keep one stack." : ", send new pickups."));
        } else FieldKit.tell(player, "Hold a linked Wireless Grid in range.");
    }

    void collect(ServerPlayer player, ItemStack pickup) {
        if (sample.isEmpty() || !ItemStack.isSameItemSameTags(sample, pickup)) return;
        var grid = player.getOffhandItem();
        var network = selected.get();
        int rank = rank(player, BATTERY);
        if (rank == 0 || !FieldKit.access(player, network, Permission.INSERT) || !inRange(player, network, grid)) return;
        int quantity = pickup.getCount();
        if (keep && rank >= 2) quantity = Math.min(quantity, SortingPouch.count(player, sample) - sample.getMaxStackSize());
        SortingPouch.send(player, sample, quantity, stack -> insert(grid, stack, cargo -> network.insertItem(cargo, cargo.getCount(), Action.PERFORM)));
    }

    void tick(ServerPlayer player) {
        var grid = player.getOffhandItem();
        if (!(grid.getItem() instanceof WirelessGridItem)) return;
        if (until > player.level().getGameTime() && rank(player, RANGE) > 0) {
            var network = linked(player, grid);
            if (network != null) {
                var report = signal(player, network);
                String text = report.nearest == null ? "No working transmitter." : report.margin > 0
                        ? (int) report.margin + " blocks inside coverage" : (int) Math.ceil(-report.margin) + " blocks outside coverage";
                if (bearing && report.nearest != null && rank(player, RANGE) >= 2)
                    text += " | Tower offset: " + report.nearest.subtract(player.blockPosition()).toShortString();
                player.displayClientMessage(Component.literal(text), true);
            }
        }
        if (!keep || sample.isEmpty() || !(sample.isEdible() || sample.getItem() instanceof ArrowItem || sample.getItem() instanceof BlockItem)
                || rank(player, BATTERY) < 3) return;
        int missing = sample.getMaxStackSize() - SortingPouch.count(player, sample);
        if (missing <= 0) return;
        var network = selected.get();
        int cost = Math.max(1, RS.SERVER_CONFIG.getWirelessGrid().getExtractUsage());
        if (!FieldKit.access(player, network, Permission.EXTRACT) || !charge(grid, cost, true) || !inRange(player, network, grid)) return;
        var inventory = player.getInventory();
        if (inventory.getFreeSlot() < 0 && inventory.getSlotWithRemainingSpace(sample) < 0) return;
        var result = network.extractItem(sample, missing, Action.PERFORM);
        if (result.isEmpty()) return;
        charge(grid, cost, false);
        inventory.placeItemBackInInventory(result);
    }
}
