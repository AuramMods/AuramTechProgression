package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import art.arcane.auramtechprogression.compat.enderio.BundleRoute.Port;
import com.enderio.enderio.api.EnderIOCapabilities;
import com.enderio.enderio.api.filter.ItemFilterContext;
import com.enderio.enderio.api.filter.ItemFilterDirection;
import com.enderio.enderio.api.io.RedstoneControl;
import com.enderio.enderio.content.conduits.type.item.ItemConduit;
import com.enderio.enderio.content.conduits.type.item.ItemConduitConnectionConfig;
import com.enderio.enderio.content.machines.sag_mill.SagMillBlockEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.ItemHandlerHelper;

final class ConduitLens {
    private enum Stop {
        SOURCE("Extraction is off"), EXTRACT("Output filter"), COLOR("Colors do not match"),
        INSERT("Input filter"), FULL("Full or incompatible storage"), OPEN("Route open");

        final String text;
        Stop(String text) { this.text = text; }
    }

    private static boolean passes(Port port, ItemStack sample, boolean extract) {
        var inventory = port.bundle().getConnectionInventory(port.conduit(), port.side());
        int slot = extract ? ItemConduit.EXTRACT_FILTER_SLOT : ItemConduit.INSERT_FILTER_SLOT;
        var filter = inventory.getStackInSlot(slot).getCapability(EnderIOCapabilities.ITEM_FILTER).orElse(null);
        var handler = port.handler(ForgeCapabilities.ITEM_HANDLER);
        return handler != null && (filter == null || !filter.test(sample.copy(), new ItemFilterContext(handler,
                extract ? ItemFilterDirection.EXTRACT : ItemFilterDirection.INSERT)).isEmpty());
    }

    static ItemConduitConnectionConfig config(Port port) {
        return (ItemConduitConnectionConfig) port.node().getConnectionConfig(port.side());
    }

    private static Stop diagnose(BundleRoute route, ItemStack sample) {
        var source = route.source();
        var destination = route.destination();
        if (!config(source).canExtract(source.node())) return Stop.SOURCE;
        if (!passes(source, sample, true)) return Stop.EXTRACT;
        if (config(source).extractChannel() != config(destination).insertChannel()) return Stop.COLOR;
        if (!passes(destination, sample, false)) return Stop.INSERT;
        return ItemHandlerHelper.insertItem(destination.handler(ForgeCapabilities.ITEM_HANDLER), sample.copy(), true)
                .getCount() == sample.getCount() ? Stop.FULL : Stop.OPEN;
    }

    static boolean tap(ServerPlayer player, SagMillBlockEntity mill, ItemStack sample) {
        int rank = EnderTools.rank(player, mill, Perk.MILL);
        if (rank == 0) return false;
        boolean edit = EnderTools.item(sample, "yeta_wrench");
        var output = SagMillBlockEntity.OUTPUT.getItemStacks(mill.getInventory()).stream()
                .filter(stack -> !stack.isEmpty() && (edit || sample.isEmpty() || ItemStack.isSameItemSameTags(stack, sample)))
                .findFirst().orElse(ItemStack.EMPTY);
        if (output.isEmpty()) {
            EnderTools.say(player, "Pick an item still in the mill’s output.");
            return true;
        }
        var routes = BundleRoute.from(player, mill, Perk.MILL).stream()
                .filter(route -> config(route.destination()).isInsert() && route.destination().handler(ForgeCapabilities.ITEM_HANDLER) != null)
                .sorted((left, right) -> Integer.compare(config(right.destination()).priority(), config(left.destination()).priority())).toList();
        if (routes.isEmpty()) {
            EnderTools.say(player, "No connected storage in reach.");
            return true;
        }
        var route = routes.get(0);
        var stop = diagnose(route, output);
        boolean atSource = stop == Stop.SOURCE || stop == Stop.EXTRACT;
        var port = atSource ? route.source() : route.destination();
        for (var step = atSource ? null : route.path(); step != null; step = step.previous()) {
            var pos = step.bundle().getBlockPos();
            player.serverLevel().sendParticles(player, ParticleTypes.END_ROD, true, pos.getX() + .5,
                    pos.getY() + 1.05, pos.getZ() + .5, 8, .12, .1, .12, .01);
        }
        var pos = port.bundle().getBlockPos();
        player.serverLevel().sendParticles(player, stop == Stop.OPEN ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.FLAME,
                true, pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5, 14, .2, .1, .2, .01);
        EnderTools.say(player, output.getHoverName().getString() + ": " + (rank > 1 ? stop.text : "Route") + " at " + pos.toShortString());
        if (edit && rank == 3 && stop != Stop.OPEN) {
            if (stop == Stop.INSERT || stop == Stop.EXTRACT) {
                var inventory = port.bundle().getConnectionInventory(port.conduit(), port.side());
                int slot = atSource ? ItemConduit.EXTRACT_FILTER_SLOT : ItemConduit.INSERT_FILTER_SLOT;
                if (player.getInventory().getFreeSlot() == -1) EnderTools.say(player, "Make room for the filter.");
                else ItemHandlerHelper.giveItemToPlayer(player, inventory.extractItem(slot, 1, false));
            } else {
                var updated = switch (stop) {
                    case SOURCE -> config(port).withIsExtract(true).withExtractRedstoneControl(RedstoneControl.ALWAYS_ACTIVE);
                    case COLOR -> config(port).withInsertChannel(config(route.source()).extractChannel());
                    case FULL -> config(port).withIsInsert(false);
                    default -> config(port);
                };
                port.bundle().setConnectionConfig(port.conduit(), port.side(), updated);
                EnderTools.say(player, stop == Stop.FULL ? "Stopped deliveries to that storage." : "Connection updated.");
            }
        }
        return true;
    }
}
