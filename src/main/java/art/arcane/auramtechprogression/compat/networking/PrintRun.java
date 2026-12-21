package art.arcane.auramtechprogression.compat.networking;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageHelper;
import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.blockentity.misc.InscriberRecipes;
import appeng.recipes.handlers.InscriberRecipe;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations.Perk;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class PrintRun {
    private record Job(InscriberBlockEntity start, InscriberRecipe recipe, long expires) {}
    private static final Map<ServerPlayer, Job> JOBS = new WeakHashMap<>();

    static void clear(ServerPlayer player) {
        JOBS.remove(player);
    }

    static void tap(ServerPlayer player, InscriberBlockEntity start, int rank) {
        var sample = player.getOffhandItem();
        if (sample.is(Items.STICK)) {
            JOBS.remove(player);
            NetworkingTools.say(player, "Print run cancelled. Materials stay in the presses.");
            return;
        }
        var grid = start.getMainNode().getGrid();
        if (!start.getMainNode().isActive() || grid == null) {
            NetworkingTools.say(player, "Power the Inscriber first.");
            return;
        }
        for (var recipe : InscriberRecipes.getRecipes(player.level())) {
            if (!recipe.getMiddleInput().test(new ItemStack(Items.REDSTONE)) || recipe.getBottomOptional().isEmpty()) continue;
            var circuit = print(player, recipe.getTopOptional());
            if (!sample.is(recipe.getResultItem().getItem()) && (circuit == null || sample.isEmpty() || !circuit.getTopOptional().test(sample))) continue;
            var presses = machines(player, grid);
            for (var ingredient : List.of(recipe.getTopOptional(), recipe.getBottomOptional())) {
                var matching = print(player, ingredient);
                if (matching == null) continue;
                boolean ready = output(presses, ingredient) != null || stock(grid, ingredient) != null;
                String status = ready ? "Ready" : rank >= 2 ? feed(grid, presses, matching) : "Missing";
                NetworkingTools.say(player, status + ": " + matching.getResultItem().getHoverName().getString());
            }
            if (rank == 3) {
                JOBS.put(player, new Job(start, recipe, player.level().getGameTime() + 2400));
                NetworkingTools.say(player, "Waiting up to two minutes for both prints, redstone and an empty Inscriber.");
                tick(player);
            }
            return;
        }
        NetworkingTools.say(player, "Hold a processor or its circuit press in your off hand.");
    }

    private static InscriberRecipe print(ServerPlayer player, Ingredient ingredient) {
        for (var recipe : InscriberRecipes.getRecipes(player.level())) if (ingredient.test(recipe.getResultItem())) return recipe;
        return null;
    }

    private static List<InscriberBlockEntity> machines(ServerPlayer player, IGrid grid) {
        List<InscriberBlockEntity> result = new ArrayList<>();
        int scanned = 0;
        for (var machine : grid.getMachines(InscriberBlockEntity.class)) {
            if (++scanned > 64) break;
            if (machine.getLevel() == player.level() && !machine.isRemoved() && machine.getMainNode().isActive()
                    && NetworkingAdaptations.access(player, Perk.INSCRIBE, machine.getBlockPos())) result.add(machine);
        }
        return result;
    }

    private static InscriberBlockEntity output(List<InscriberBlockEntity> machines, Ingredient ingredient) {
        for (var machine : machines) if (!machine.isSmash() && ingredient.test(machine.getInternalInventory().getStackInSlot(3))) return machine;
        return null;
    }

    private static AEItemKey stock(IGrid grid, Ingredient ingredient) {
        for (var stack : ingredient.getItems()) {
            var key = AEItemKey.of(stack);
            if (key != null && grid.getStorageService().getInventory().extract(key, 1, Actionable.SIMULATE, IActionSource.empty()) == 1) return key;
        }
        return null;
    }

    private static ItemStack take(IGrid grid, AEItemKey key) {
        return key != null && StorageHelper.poweredExtraction(grid.getEnergyService(), grid.getStorageService().getInventory(),
                key, 1, IActionSource.empty()) == 1 ? key.toStack() : ItemStack.EMPTY;
    }

    private static String feed(IGrid grid, List<InscriberBlockEntity> machines, InscriberRecipe recipe) {
        var key = stock(grid, recipe.getMiddleInput());
        if (key == null) return "No material";
        for (var press : machines) {
            var inv = press.getInternalInventory();
            if (press.isSmash() || !inv.getStackInSlot(2).isEmpty() || !inv.getStackInSlot(3).isEmpty()) continue;
            if (InscriberRecipes.findRecipe(press.getLevel(), key.toStack(), inv.getStackInSlot(0), inv.getStackInSlot(1), false) != recipe) continue;
            var material = take(grid, key);
            if (material.isEmpty()) return "Check grid power";
            inv.setItemDirect(2, material);
            return "Sent to press";
        }
        return "Needs a free press";
    }

    static void tick(ServerPlayer player) {
        var job = JOBS.get(player);
        if (job == null) return;
        var start = job.start();
        if (start.isRemoved() || start.getLevel() != player.level() || player.level().getGameTime() >= job.expires()
                || NetworkingAdaptations.benefit(player, Perk.INSCRIBE) < 3 || !NetworkingAdaptations.access(player, Perk.INSCRIBE, start.getBlockPos())) {
            JOBS.remove(player);
            return;
        }
        var grid = start.getMainNode().getGrid();
        if (grid == null || !start.getMainNode().isActive()) return;
        var machines = machines(player, grid);
        for (var line : machines) {
            var inv = line.getInternalInventory();
            if (line.isSmash() || !inv.isEmpty()) continue;
            var recipe = job.recipe();
            var inputs = List.of(recipe.getTopOptional(), recipe.getBottomOptional(), recipe.getMiddleInput());
            List<ItemStack> taken = new ArrayList<>();
            for (var ingredient : inputs) {
                var press = output(machines, ingredient);
                if (press == null && stock(grid, ingredient) == null) return;
            }
            for (var ingredient : inputs) {
                var press = output(machines, ingredient);
                var item = press == null ? take(grid, stock(grid, ingredient)) : press.getInternalInventory().extractItem(3, 1, false);
                if (item.isEmpty()) {
                    taken.forEach(player.getInventory()::placeItemBackInInventory);
                    JOBS.remove(player);
                    NetworkingTools.say(player, "Line stopped. Check power. Loose parts returned to you.");
                    return;
                }
                taken.add(item);
            }
            for (int slot = 0; slot < taken.size(); slot++) inv.setItemDirect(slot, taken.get(slot));
            JOBS.remove(player);
            NetworkingTools.say(player, "Sent the set to " + line.getBlockPos().toShortString());
            return;
        }
    }
}
