package art.arcane.auramtechprogression.compat.projectred;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import mrtjp.projectred.api.IScrewdriver;
import mrtjp.projectred.expansion.item.IRechargableBattery;
import mrtjp.projectred.fabrication.editor.EditorDataUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.UUID;
import java.util.WeakHashMap;

public final class ElectricianWorkshop {
    private static final WeakHashMap<Container, Claim[]> CLAIMS = new WeakHashMap<>();
    private static final String COMMISSIONED = "auram.electrician.commissioned";

    private ElectricianWorkshop() {}

    public record MenuAction(Container inventory, ItemStack[] before, Station station) {}

    public static MenuAction beforeClick(AbstractContainerMenu menu, ServerPlayer player) {
        if (!(menu instanceof ElectricianMenu workshop) || menu != player.containerMenu
                || !GameplaySkillXp.eligible(player) || !menu.stillValid(player) || menu.slots.size() <= 36) return null;
        BlockEntity tile = workshop.auram$workshopTile();
        if (tile == null || tile.isRemoved() || tile.getLevel() != player.level()) return null;
        var station = Station.of(tile);
        if (station == null) return null;
        var inventory = menu.getSlot(36).container;
        ItemStack[] before = new ItemStack[inventory.getContainerSize()];
        for (int i = 0; i < before.length; i++) before[i] = inventory.getItem(i).copy();
        return new MenuAction(inventory, before, station);
    }

    public static void afterClick(ServerPlayer player, MenuAction action) {
        if (action == null) return;
        var station = action.station;
        var inventory = action.inventory;
        for (int slot = 0; slot < action.before.length; slot++) {
            ItemStack before = action.before[slot];
            ItemStack after = inventory.getItem(slot);
            boolean same = ItemStack.isSameItemSameTags(before, after);
            if (same && before.getCount() == after.getCount()) continue;
            if (station.isSource(slot)) {
                if (!after.isEmpty() && (!same || after.getCount() > before.getCount())) {
                    Claim[] claims = CLAIMS.computeIfAbsent(inventory, key -> new Claim[key.getContainerSize()]);
                    claims[slot] = new Claim(player.getUUID(), after, after.copy());
                } else {
                    clear(inventory, slot);
                }
            }
        }
    }

    public static void fabricate(BlockEntity tile, Container inventory, Runnable finish) {
        Station station = Station.of(tile);
        ServerPlayer player = station == null ? null : operator(tile, inventory, station.firstSource, false);
        boolean empty = player != null && inventory.getItem(station.output).isEmpty();
        finish.run();
        if (empty) collect(player, station, inventory.getItem(station.output));
    }

    private static void collect(ServerPlayer player, Station station, ItemStack result) {
        var id = ElectricianProgress.id(result);
        if (!id.getNamespace().equals("projectred_fabrication") || result.getTag() == null) return;
        boolean valid = switch (station) {
            case PLOT -> id.getPath().equals("photomask_set");
            case ETCH -> id.getPath().equals("valid_die");
            case PACKAGE -> id.getPath().equals("fabricated_gate");
            default -> false;
        };
        if (valid && EditorDataUtils.canFabricate(result.getTag())) {
            ElectricianProgress.work(player, station.receipt, 18, "fabrication", 3, 45);
        }
    }

    public static ServerPlayer operator(BlockEntity tile, Container inventory, int slot, boolean charging) {
        Claim[] claims = CLAIMS.get(inventory);
        if (claims == null || claims[slot] == null) return null;
        Claim claim = claims[slot];
        ItemStack stack = inventory.getItem(slot);
        if (stack.isEmpty() || claim.stack != stack
                || !charging && !ItemStack.isSameItemSameTags(claim.original, stack)
                || stack.getCount() > claim.original.getCount()) {
            clear(inventory, slot);
            return null;
        }
        var level = tile.getLevel();
        if (level == null || level.getServer() == null || tile.isRemoved()) return null;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(claim.owner);
        if (!GameplaySkillXp.eligible(player) || player.level() != level
                || player.distanceToSqr(tile.getBlockPos().getCenter()) > 256.0) return null;
        return player;
    }

    public static void charged(ServerPlayer player, Container inventory, int slot, boolean transferred) {
        if (player == null || !transferred) return;
        var stack = inventory.getItem(slot);
        Claim[] claims = CLAIMS.get(inventory);
        if (claims != null) claims[slot] = stack.isEmpty() ? null : new Claim(player.getUUID(), stack, stack.copy());
        if (stack.getItem() instanceof IRechargableBattery || stack.getItem() instanceof IScrewdriver) {
            ElectricianProgress.work(player, "charge/transferred", 15, "charging", 0, 0);
        }
    }

    public static void commissioned(BlockEntity tile, String key) {
        if (!tile.getPersistentData().getString(COMMISSIONED).equals(key)) {
            tile.getPersistentData().putString(COMMISSIONED, key);
            tile.setChanged();
        }
    }

    private static void clear(Container inventory, int slot) {
        Claim[] claims = CLAIMS.get(inventory);
        if (claims != null) claims[slot] = null;
    }

    private record Claim(UUID owner, ItemStack stack, ItemStack original) {}

    public enum Station {
        CHARGER(0, 7, -1, null),
        PLOT(1, 1, 2, "ic/plotted"),
        ETCH(1, 1, 2, "ic/die"),
        PACKAGE(4, 4, 9, "ic/packaged");

        private final int firstSource;
        private final int lastSource;
        private final int output;
        private final String receipt;

        Station(int firstSource, int lastSource, int output, String receipt) {
            this.firstSource = firstSource;
            this.lastSource = lastSource;
            this.output = output;
            this.receipt = receipt;
        }

        static Station of(BlockEntity tile) {
            var id = BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock());
            if (!ElectricianProgress.projectRed(id)) return null;
            return switch (id.getPath()) {
                case "charging_bench" -> CHARGER;
                case "plotting_table" -> PLOT;
                case "lithography_table" -> ETCH;
                case "packaging_table" -> PACKAGE;
                default -> null;
            };
        }

        boolean isSource(int slot) {
            return slot >= firstSource && slot <= lastSource;
        }

    }
}
