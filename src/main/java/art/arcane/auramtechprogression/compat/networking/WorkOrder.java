package art.arcane.auramtechprogression.compat.networking;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageHelper;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.items.tools.powered.WirelessTerminalItem;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations.Perk;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

final class WorkOrder {
    private record Request(AEItemKey key, int count, BlockPos target, int step) {}

    private static final Map<ServerPlayer, ChestBlockEntity> CHESTS = new WeakHashMap<>();
    private static final Map<ServerPlayer, WorkOrder> ORDERS = new WeakHashMap<>();
    private final Restock restock = new Restock();
    private final IGrid grid;
    private final BlockPos site;
    private final ChestBlockEntity chest;
    private final BlockEntity cannon;
    private final long until;
    private final ArrayDeque<Request> materials;
    private final boolean follow;
    private final ItemStack plan;
    private Request current;
    private int supplied;

    private WorkOrder(IGrid grid, BlockPos site, ChestBlockEntity chest, BlockEntity cannon, long until,
                      ArrayDeque<Request> materials, boolean follow) {
        this.grid = grid;
        this.site = site;
        this.chest = chest;
        this.cannon = cannon;
        this.until = until;
        this.materials = materials;
        this.follow = follow;
        this.plan = cannon == null ? ItemStack.EMPTY : Cannon.plan(cannon).copy();
    }

    private static IGrid link(ServerPlayer player, WirelessTerminalItem terminal) {
        var stack = player.getMainHandItem();
        var link = terminal.getLinkedPosition(stack);
        if (link == null || link.dimension() != player.level().dimension() || !player.level().hasChunkAt(link.pos())
                || terminal.getAECurrentPower(stack) < 1) return null;
        var host = new WirelessTerminalMenuHost(player, player.getInventory().selected, stack, (actor, menu) -> {});
        var node = host.getActionableNode();
        return node != null && node.isActive() ? node.getGrid() : null;
    }

    static void tap(ServerPlayer player, WirelessTerminalItem terminal, BlockPos pos, int rank) {
        var sample = player.getOffhandItem();
        var target = player.level().getBlockEntity(pos);
        if (sample.is(Items.STICK)) {
            stop(player);
            CHESTS.remove(player);
            NetworkingTools.say(player, "Delivery stopped. Chest cleared. Submitted crafts stay on the grid.");
            return;
        }
        var grid = link(player, terminal);
        if (grid == null) {
            NetworkingTools.say(player, "Charge and link the terminal, then stand within wireless range.");
            return;
        }
        if (rank >= 2 && target instanceof ChestBlockEntity chest && sample.isEmpty()) {
            if (chest.canOpen(player)) {
                stop(player);
                CHESTS.put(player, chest);
                NetworkingTools.say(player, "Delivery chest marked. Tap the build next.");
            }
            return;
        }
        var destination = rank >= 2 ? CHESTS.get(player) : null;
        var cannon = ModList.get().isLoaded("create") && Cannon.matches(target) ? target : null;
        boolean checklist = cannon != null && sample.is(Items.PAPER);
        boolean follow = rank == 3 && cannon != null && !checklist;
        if (follow && (destination == null || destination.getBlockPos().distManhattan(pos) != 1)) {
            NetworkingTools.say(player, "Mark a chest next to this Schematicannon first.");
            return;
        }
        var materials = new ArrayDeque<Request>();
        if (checklist) {
            if (!Cannon.readChecklist(cannon, materials)) {
                NetworkingTools.say(player, "Use a ready Schematicannon. Load the whole build and use up to 27 material types.");
                return;
            }
        } else if (cannon != null) {
            if (!Cannon.loaded(cannon)) {
                NetworkingTools.say(player, "Load a schematic first.");
                return;
            }
            if (!follow) {
                var request = Cannon.request(cannon);
                if (request == null) {
                    NetworkingTools.say(player, "No missing item. Hold paper to order the ready plan.");
                    return;
                }
                materials.add(request);
            }
        } else {
            var stack = sample.isEmpty() ? new ItemStack(player.level().getBlockState(pos).getBlock().asItem()) : sample;
            if (stack.isEmpty()) {
                NetworkingTools.say(player, "Hold a sample or point at a build that needs a block.");
                return;
            }
            materials.add(new Request(AEItemKey.of(stack), stack.getCount(), pos, 0));
        }
        stop(player);
        ORDERS.put(player, new WorkOrder(grid, pos, destination, cannon, player.level().getGameTime() + 6000, materials, follow));
        NetworkingTools.say(player, follow ? "Supplying the Schematicannon for five minutes. Keep holding the terminal."
                : checklist ? "Ordering this plan once. Keep holding the terminal."
                : "Requested " + materials.element().count() + " " + materials.element().key().getDisplayName().getString() + ". Keep holding the terminal.");
        tick(player);
    }

    static void clear(ServerPlayer player) {
        stop(player);
        CHESTS.remove(player);
    }

    private static void stop(ServerPlayer player) {
        var order = ORDERS.remove(player);
        if (order != null) order.restock.cancel();
    }

    static void tick(ServerPlayer player) {
        var order = ORDERS.get(player);
        if (order == null) return;
        if (!(player.getMainHandItem().getItem() instanceof WirelessTerminalItem terminal)
                || player.level().getGameTime() >= order.until || link(player, terminal) != order.grid
                || NetworkingAdaptations.benefit(player, Perk.REACH) < (order.follow ? 3 : order.chest != null ? 2 : 1)
                || !NetworkingAdaptations.access(player, Perk.REACH, order.site)
                || order.cannon != null && (player.level().getBlockEntity(order.site) != order.cannon
                || !Cannon.loaded(order.cannon) || !ItemStack.matches(order.plan, Cannon.plan(order.cannon)))
                || order.chest != null && (order.chest.isRemoved() || order.chest.getLevel() != player.level()
                || !NetworkingAdaptations.access(player, Perk.REACH, order.chest.getBlockPos()) || !order.chest.canOpen(player))) {
            stop(player);
            NetworkingTools.say(player, "Delivery stopped. Check the terminal, site and chest.");
            return;
        }
        order.deliver(player, terminal);
    }

    private void deliver(ServerPlayer player, WirelessTerminalItem terminal) {
        var request = follow ? Cannon.request(cannon) : materials.element();
        if (request == null) return;
        if (!request.equals(current)) {
            restock.cancel();
            current = request;
            supplied = 0;
        }
        if (supplied >= request.count()) return;
        var key = request.key();
        var target = chest == null ? new PlayerMainInvWrapper(player.getInventory()) : new InvWrapper(chest);
        int present = 0;
        for (int slot = 0; slot < target.getSlots(); slot++) {
            var stack = target.getStackInSlot(slot);
            if (key.matches(stack)) present += stack.getCount();
        }
        supplied = Math.max(supplied, present);
        int missing = Math.min(request.count() - supplied, key.getMaxStackSize());
        if (missing <= 0) {
            complete(player);
            return;
        }
        int room = missing - ItemHandlerHelper.insertItemStacked(target, key.toStack(missing), true).getCount();
        if (room <= 0) return;
        var store = grid.getStorageService().getInventory();
        var source = IActionSource.empty();
        if (store.extract(key, room, Actionable.SIMULATE, source) == 0) {
            if (restock.update(player, grid, key, room)) NetworkingTools.say(player, "Craft queued.");
            else if (!grid.getCraftingService().isCraftable(key) && !follow) {
                NetworkingTools.say(player, "Order stopped. No stock or pattern for " + key.getDisplayName().getString() + ".");
                stop(player);
            }
            return;
        }
        if (!terminal.usePower(player, 1, player.getMainHandItem())) return;
        long sent = StorageHelper.poweredExtraction(grid.getEnergyService(), store, key, room, source);
        if (sent <= 0) return;
        var rest = ItemHandlerHelper.insertItemStacked(target, key.toStack((int) sent), false);
        if (!rest.isEmpty()) player.getInventory().placeItemBackInInventory(rest);
        supplied += (int) sent;
        if (supplied >= request.count()) complete(player);
    }

    private void complete(ServerPlayer player) {
        restock.cancel();
        if (follow) return;
        materials.remove();
        if (materials.isEmpty()) {
            stop(player);
            NetworkingTools.say(player, "Order delivered.");
        }
    }

    private static final class Cannon {
        static boolean matches(BlockEntity target) {
            return target instanceof SchematicannonBlockEntity;
        }

        static ItemStack plan(BlockEntity target) {
            return ((SchematicannonBlockEntity) target).inventory.getStackInSlot(0);
        }

        static boolean loaded(BlockEntity target) {
            var machine = (SchematicannonBlockEntity) target;
            return !plan(target).isEmpty() && machine.printer.isLoaded() && !machine.printer.isErrored()
                    && machine.state != SchematicannonBlockEntity.State.STOPPED;
        }

        static boolean readChecklist(BlockEntity target, ArrayDeque<Request> materials) {
            var machine = (SchematicannonBlockEntity) target;
            var list = machine.checklist;
            if (!loaded(target) || !"ready".equals(machine.statusMsg) || list.blocksNotLoaded || list.required.size() > 27) return false;
            for (var entry : list.required.object2IntEntrySet()) {
                if (entry.getIntValue() > 0) materials.add(new Request(AEItemKey.of(entry.getKey()), entry.getIntValue(), target.getBlockPos(), 0));
            }
            return !materials.isEmpty();
        }

        static Request request(BlockEntity target) {
            var machine = (SchematicannonBlockEntity) target;
            var missing = machine.missingItem;
            return missing == null || missing.isEmpty() ? null
                    : new Request(AEItemKey.of(missing), missing.getCount(), machine.printer.getCurrentTarget(), machine.blocksPlaced);
        }
    }
}
