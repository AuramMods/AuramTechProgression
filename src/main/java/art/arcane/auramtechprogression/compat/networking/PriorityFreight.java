package art.arcane.auramtechprogression.compat.networking;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.parts.automation.ExportBusPart;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations.Perk;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.IdentityHashMap;
import java.util.Map;

public final class PriorityFreight {
    private static final Map<MEStorage, PriorityFreight> HOLDS = new IdentityHashMap<>();
    private final ServerPlayer player;
    private final ExportBusPart bus;
    private final AEKey key;
    private final boolean urgent;
    private final Restock restock = new Restock();
    private long remaining;
    private long debt;

    private PriorityFreight(ServerPlayer player, ExportBusPart bus, AEKey key, long amount, boolean urgent) {
        this.player = player;
        this.bus = bus;
        this.key = key;
        this.remaining = amount;
        this.urgent = urgent;
    }

    static boolean reserved(IGrid grid) {
        return HOLDS.containsKey(grid.getStorageService().getInventory());
    }

    static void clear(ServerPlayer player) {
        HOLDS.values().removeIf(hold -> {
            if (hold.player != player) return false;
            hold.restock.cancel();
            return true;
        });
    }

    static void tap(ServerPlayer player, ExportBusPart bus, int rank) {
        var grid = bus.getMainNode().getGrid();
        if (grid == null || NetworkingProgress.owner(bus.getMainNode().getNode()) != player) return;
        var store = grid.getStorageService().getInventory();
        var active = HOLDS.get(store);
        if (active != null) {
            if (active.player != player) {
                NetworkingTools.say(player, "This grid already has a freight order.");
                return;
            }
            clear(player);
            NetworkingTools.say(player, "Freight released.");
            return;
        }
        var key = bus.getConfig().getKey(0);
        long count;
        if (key instanceof AEItemKey item) count = item.getMaxStackSize();
        else if (rank == 3 && key != null && ritualCell(player, grid, key)) count = 64L * Math.max(1, key.getAmountPerOperation());
        else {
            NetworkingTools.say(player, "Set the first export filter. Mana and Source need rank III and a matching drive cell.");
            return;
        }
        long held = store.extract(key, count, Actionable.SIMULATE, IActionSource.ofMachine(bus));
        if (held == 0) {
            NetworkingTools.say(player, "No matching stock on this grid.");
            return;
        }
        clear(player);
        boolean urgent = rank >= 2 && player.getOffhandItem().is(Items.REDSTONE_TORCH);
        HOLDS.put(store, new PriorityFreight(player, bus, key, held, urgent));
        NetworkingTools.say(player, "Reserved " + held + " " + key.getDisplayName().getString() + (urgent ? ". Your urgent jobs can borrow it." : "."));
    }

    private static boolean ritualCell(ServerPlayer player, IGrid grid, AEKey key) {
        String mod = key.getType().getId().getNamespace();
        if (!mod.equals("appbot") && !mod.equals("arseng")) return false;
        int scanned = 0;
        for (var drive : grid.getActiveMachines(DriveBlockEntity.class)) {
            if (++scanned > 64) break;
            if (drive.getLevel() != player.level() || !NetworkingAdaptations.access(player, Perk.BUS, drive.getBlockPos())) continue;
            for (int slot = 0; slot < drive.getCellCount(); slot++) {
                var cell = drive.getOriginalCellInventory(slot);
                if (cell != null && cell.extract(key, 1, Actionable.SIMULATE, IActionSource.empty()) == 1) return true;
            }
        }
        return false;
    }

    private boolean valid(MEStorage store) {
        var node = bus.getMainNode().getNode();
        return node != null && node.getLevel() == player.level() && node.getGrid().getStorageService().getInventory() == store
                && key.equals(bus.getConfig().getKey(0)) && NetworkingProgress.owner(node) == player
                && NetworkingAdaptations.benefit(player, Perk.BUS) >= (!(key instanceof AEItemKey) ? 3 : urgent ? 2 : 1)
                && NetworkingAdaptations.access(player, Perk.BUS, bus.getHost().getBlockEntity().getBlockPos());
    }

    public static long extract(MEStorage store, AEKey key, long amount, Actionable mode, IActionSource source, Operation<Long> original) {
        var server = ServerLifecycleHooks.getCurrentServer();
        var hold = server != null && server.isSameThread() ? HOLDS.get(store) : null;
        if (hold == null || !hold.key.equals(key) || !hold.valid(store)) return original.call(key, amount, mode, source);
        boolean bus = source.machine().orElse(null) == hold.bus;
        boolean borrow = hold.urgent && source.player().orElse(null) == hold.player;
        long free = bus ? amount : Math.max(0, original.call(key, Math.min(amount, Long.MAX_VALUE - hold.remaining) + hold.remaining,
                Actionable.SIMULATE, source) - hold.remaining);
        long taken = original.call(key, borrow ? amount : Math.min(free, amount), mode, source);
        if (mode == Actionable.MODULATE && taken > 0) {
            if (bus) hold.remaining = Math.max(0, hold.remaining - taken);
            else if (taken > free) hold.debt = Math.min(hold.remaining, hold.debt + taken - free);
        }
        return taken;
    }

    static void tick(ServerPlayer player) {
        for (var entry : HOLDS.entrySet()) {
            var hold = entry.getValue();
            if (hold.player != player) continue;
            if (hold.remaining == 0 || !hold.valid(entry.getKey())) clear(player);
            else if (hold.debt > 0) {
                long stock = entry.getKey().extract(hold.key, hold.remaining, Actionable.SIMULATE, IActionSource.ofMachine(hold.bus));
                hold.debt = Math.min(hold.debt, hold.remaining - stock);
                if (hold.restock.update(player, hold.bus.getMainNode().getGrid(), hold.key, hold.debt)) hold.debt = 0;
            }
            return;
        }
    }
}
