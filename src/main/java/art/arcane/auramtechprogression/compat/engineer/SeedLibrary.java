package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations.Perk;
import blusunrize.immersiveengineering.api.crafting.ClocheRecipe;
import blusunrize.immersiveengineering.common.blocks.metal.ClocheBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.Map;
import java.util.WeakHashMap;

public final class SeedLibrary {
    private record Pair(ItemStack seed, ItemStack soil) {
        boolean matches(ItemStack otherSeed, ItemStack otherSoil) {
            return ItemStack.isSameItemSameTags(seed, otherSeed) && ItemStack.isSameItemSameTags(soil, otherSoil);
        }
    }

    private static final Map<ServerPlayer, SeedLibrary> libraries = new WeakHashMap<>();
    private Pair pair;
    private ChestBlockEntity supply;
    private ChestBlockEntity pantry;
    private ItemStack crop;
    private ClocheBlockEntity next;

    static boolean tap(ServerPlayer player, BlockEntity block) {
        if (block == null) return false;
        int rank = FieldKit.rank(player, Perk.CLOCHE, block.getBlockPos());
        if (rank == 0) return false;
        var library = libraries.computeIfAbsent(player, ignored -> new SeedLibrary());
        boolean book = player.getMainHandItem().is(Items.BOOK);
        if (book && block instanceof ChestBlockEntity chest && valid(player, chest)) {
            if (player.getOffhandItem().isEmpty()) {
                library.supply = chest;
                return FieldKit.say(player, "Seed in slot one, soil in slot two.");
            }
            if (rank < 3) return false;
            library.pantry = chest;
            library.crop = player.getOffhandItem().copyWithCount(1);
            return FieldKit.say(player, "Change crops below 16 " + library.crop.getHoverName().getString() + ".");
        }
        if (!(block instanceof ClocheBlockEntity cloche) || cloche.isDummy() || EngineerProgress.owner(cloche) != player) return false;
        var inventory = cloche.getInventory();
        var seed = inventory.get(1);
        var soil = inventory.get(0);
        if (book && cloche.cachedRecipe.get() != null) {
            library.pair = new Pair(seed.copyWithCount(1), soil.copyWithCount(1));
            return FieldKit.say(player, "Saved " + seed.getHoverName().getString() + " on " + soil.getHoverName().getString() + ".");
        }
        if (library.pair == null || !valid(player, library.supply)) return FieldKit.say(player, "Save a planting and mark a single supply chest first.");
        if (seed.isEmpty() && soil.isEmpty()) {
            return FieldKit.say(player, library.swap(player, cloche, false) ? "Planted from storage." : "Check the seed and soil in the first two slots.");
        }
        if (rank < 2 || book) return false;
        library.next = library.next == cloche ? null : cloche;
        return FieldKit.say(player, library.next == null ? "Crop change cancelled." : "Crop change queued after harvest.");
    }

    private static boolean valid(ServerPlayer player, ChestBlockEntity chest) {
        return chest != null && !chest.isRemoved() && chest.getLevel() == player.level()
                && EngineerAdaptations.access(player, Perk.CLOCHE, chest.getBlockPos())
                && chest.getBlockState().getValue(ChestBlock.TYPE) == ChestType.SINGLE && chest.canOpen(player);
    }

    private boolean swap(ServerPlayer player, ClocheBlockEntity cloche, boolean afterHarvest) {
        if (!valid(player, supply)) return false;
        var seed = supply.getItem(0);
        var soil = supply.getItem(1);
        if (!pair.matches(seed, soil)) return false;
        var recipe = ClocheRecipe.findRecipe(player.level(), seed, soil, null);
        if (recipe == null) return false;
        if (afterHarvest && pantry != null) {
            if (!valid(player, pantry) || FieldKit.rank(player, Perk.CLOCHE, pantry.getBlockPos()) < 3
                    || recipe.getOutputs(seed, soil).stream().noneMatch(result -> ItemStack.isSameItemSameTags(result.get(), crop))) return false;
            int count = 0;
            for (int slot = 0; slot < pantry.getContainerSize(); slot++) {
                var stack = pantry.getItem(slot);
                if (ItemStack.isSameItemSameTags(stack, crop)) count += stack.getCount();
            }
            if (count >= 16) return false;
        }
        var inventory = cloche.getInventory();
        if (afterHarvest && (seed.getCount() != 1 || soil.getCount() != 1)) return false;
        var previousSeed = inventory.set(1, supply.removeItem(0, 1));
        var previousSoil = inventory.set(0, supply.removeItem(1, 1));
        if (afterHarvest) {
            supply.setItem(0, previousSeed);
            supply.setItem(1, previousSoil);
        }
        supply.setChanged();
        cloche.doGraphicalUpdates();
        return true;
    }

    public static void harvest(ServerPlayer player, ClocheBlockEntity cloche) {
        var library = libraries.get(player);
        if (library == null || library.next != cloche || FieldKit.rank(player, Perk.CLOCHE, cloche.getBlockPos()) < 2) return;
        if (library.swap(player, cloche, true)) {
            library.next = null;
            FieldKit.say(player, "Harvest complete. Changed planting.");
        }
    }

    static void tick(ServerPlayer player) {
        var library = libraries.get(player);
        if (library == null) return;
        int rank = EngineerAdaptations.benefit(player, Perk.CLOCHE);
        if (rank == 0 || library.supply != null && !valid(player, library.supply)
                || library.pantry != null && (!valid(player, library.pantry) || rank < 3)
                || library.next != null && (rank < 2 || EngineerProgress.owner(library.next) != player
                || !EngineerAdaptations.access(player, Perk.CLOCHE, library.next.getBlockPos()))) clear(player);
    }

    static void clear(ServerPlayer player) {
        libraries.remove(player);
    }
}
