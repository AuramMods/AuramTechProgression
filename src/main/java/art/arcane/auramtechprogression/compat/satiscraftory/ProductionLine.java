package art.arcane.auramtechprogression.compat.satiscraftory;

import art.arcane.satiscraftory.block.entity.CraftingMachineBlockEntity;
import art.arcane.satiscraftory.recipe.CraftingMachineRecipes;
import art.arcane.satiscraftory.recipe.CraftingMachineRecipes.Choice;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

import java.util.*;

import static art.arcane.auramtechprogression.compat.satiscraftory.FactoryFloor.*;
import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.*;
import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.Perk.*;

public final class ProductionLine {
    private record Recipe(ResourceLocation recipe, ItemStack output) {
        static Recipe read(CraftingMachineBlockEntity machine) {
            return new Recipe(machine.recipeId(), machine.template());
        }

        int index(CraftingMachineBlockEntity machine) {
            var choices = CraftingMachineRecipes.find(machine.getLevel(), output, machine.spec().inputSlots());
            for (int index = 0; index < choices.size(); index++) if (choices.get(index).id().equals(recipe)) return index;
            return -1;
        }
    }

    private static final class Stage {
        Choice next;
        Choice current;
        long priority;
    }

    private record Pull(BarrelBlockEntity barrel, int slot, int amount) {}
    private final Map<CraftingMachineBlockEntity, Stage> stages = new LinkedHashMap<>();
    private final Map<CraftingMachineBlockEntity, Recipe> saved = new LinkedHashMap<>();
    private final Map<CraftingMachineBlockEntity, Recipe> returning = new LinkedHashMap<>();
    private CraftingMachineBlockEntity counted;
    private int remaining;
    private boolean switching;
    private long sequence;

    private static boolean live(ServerPlayer player, CraftingMachineBlockEntity machine, Perk perk, int minimum) {
        return !machine.isRemoved() && OptimizationProgress.owner(machine) == player && at(player, machine.getBlockPos()) == machine
                && permits(player, perk, minimum, machine.getBlockPos(), true);
    }

    void use(ServerPlayer player, CraftingMachineBlockEntity machine) {
        var hand = player.getMainHandItem();
        if (hand.is(Items.BOOK) || hand.is(Items.PAPER)) {
            if (counted != null) { tell(player, "Finish the counted order first."); return; }
            var devices = connected(player, machine, EFFICIENT).stream().filter(CraftingMachineBlockEntity.class::isInstance)
                    .map(CraftingMachineBlockEntity.class::cast).toList();
            if (devices.isEmpty() || devices.stream().anyMatch(device -> device.recipeId() == null)) {
                tell(player, "Choose a recipe at every machine. Maximum 24 devices.");
                return;
            }
            if (hand.is(Items.BOOK)) {
                saved.clear();
                for (var device : devices) saved.put(device, Recipe.read(device));
                tell(player, "Saved " + saved.size() + " recipes.");
                return;
            }
            if (devices.size() != saved.size() || !saved.keySet().containsAll(devices)) { tell(player, "Line changed. Record it again."); return; }
            boolean count = player.isShiftKeyDown();
            if (count) for (var device : devices) returning.put(device, Recipe.read(device));
            if (!apply(player, saved, count ? 3 : 2)) {
                returning.clear();
                tell(player, "Finish partly paid jobs, check recipes and make room for drained inputs.");
                return;
            }
            if (count) { counted = machine; remaining = hand.getCount(); }
            tell(player, "Line switched. " + (count ? "Return after " + remaining + " items." : "Old inputs returned."));
            return;
        }
        if (hand.is(Items.HOPPER)) {
            if (stages.remove(machine) != null) { tell(player, "Staging off."); return; }
            if (stages.size() >= 12 || machine.recipeId() == null) { tell(player, "Choose a recipe. Maximum 12 staged machines."); return; }
            var stage = new Stage();
            stage.priority = sequence++;
            stages.put(machine, stage);
            tell(player, "Staging on. Stock the barrel above this machine.");
            return;
        }
        var stage = stages.get(machine);
        if (stage == null) { tell(player, "Enable staging first."); return; }
        var choices = CraftingMachineRecipes.find(player.level(), hand, machine.spec().inputSlots());
        if (choices.isEmpty()) { tell(player, "No matching recipe."); return; }
        stage.next = choices.get(0);
        tell(player, "Queued " + stage.next.id() + " after the current batch.");
    }

    private boolean apply(ServerPlayer player, Map<CraftingMachineBlockEntity, Recipe> recipes, int minimum) {
        int slots = 0;
        var selections = new LinkedHashMap<CraftingMachineBlockEntity, Integer>();
        for (var entry : recipes.entrySet()) {
            var machine = entry.getKey();
            if (!live(player, machine, EFFICIENT, minimum) || machine.workCredit() != 0) return false;
            int index = entry.getValue().index(machine);
            if (index < 0) return false;
            selections.put(machine, index);
            var input = machine.inputInventory();
            for (int slot = 0; slot < input.getSlots(); slot++) {
                var stack = input.getStackInSlot(slot);
                if (!stack.isEmpty()) slots += (stack.getCount() + stack.getMaxStackSize() - 1) / stack.getMaxStackSize();
            }
        }
        if (player.getInventory().items.stream().filter(ItemStack::isEmpty).count() < slots) return false;
        switching = true;
        try {
            selections.forEach((machine, index) -> {
                var input = machine.inputInventory();
                for (int slot = 0; slot < input.getSlots(); slot++) {
                    var stack = input.getStackInSlot(slot);
                    if (stack.isEmpty()) continue;
                    input.setStackInSlot(slot, ItemStack.EMPTY);
                    player.getInventory().placeItemBackInInventory(stack);
                }
                machine.setTemplate(recipes.get(machine).output);
                machine.selectRecipe(index);
            });
        } finally { switching = false; }
        return true;
    }

    public static boolean paused(CraftingMachineBlockEntity machine) {
        var floor = active(machine);
        if (floor == null) return false;
        var line = floor.line;
        if (line.switching) return true;
        return line.counted != null && line.remaining <= 0 && machine.workCredit() == 0 && line.returning.containsKey(machine)
                && live(OptimizationProgress.owner(machine), machine, EFFICIENT, 3);
    }

    public static int limit(CraftingMachineBlockEntity machine, int base) {
        if (base <= 0 || machine.spec().inputSlots() == 1) return base;
        var floor = active(machine);
        return floor != null && floor.line.stages.containsKey(machine) && live(OptimizationProgress.owner(machine), machine, STAGING, 1)
                ? Math.max(1, base / 2) : base;
    }

    public static void completed(CraftingMachineBlockEntity machine, int items) {
        var floor = active(machine);
        if (floor == null) return;
        var line = floor.line;
        if (line.counted == machine) line.remaining -= items;
        var stage = line.stages.get(machine);
        if (stage != null) stage.priority = line.sequence++;
    }

    void tick(ServerPlayer player) {
        if (counted != null) {
            boolean valid = returning.keySet().stream().allMatch(machine -> live(player, machine, EFFICIENT, 3)
                    && Objects.equals(machine.recipeId(), saved.get(machine).recipe));
            if (!valid || remaining <= 0 && apply(player, returning, 3)) {
                tell(player, valid ? "Batch done. Restored previous recipes." : "Line unavailable. Return canceled.");
                returning.clear();
                counted = null;
            } else if (remaining <= 0 && player.tickCount % 100 == 0) tell(player, "Make room for leftover inputs to switch back.");
        }
        if (stages.isEmpty() || player.tickCount % 10 != 0) return;
        stages.keySet().removeIf(machine -> !live(player, machine, STAGING, 1));
        var ordered = stages.keySet().stream().sorted(Comparator.comparingLong(machine -> stages.get(machine).priority)).toList();
        int rank = rank(player, STAGING);
        for (var machine : ordered) {
            if (paused(machine)) continue;
            var stage = stages.get(machine);
            var input = machine.inputInventory();
            boolean empty = true;
            for (int slot = 0; slot < input.getSlots(); slot++) if (!input.getStackInSlot(slot).isEmpty()) empty = false;
            if (!empty) continue;
            if (stage.next != null && rank >= 2 && counted == null) {
                machine.setTemplate(stage.next.result());
                stage.next = null;
            }
            if (machine.recipeId() == null) continue;
            if (stage.current == null || !stage.current.id().equals(machine.recipeId())) {
                stage.current = machine.choices().stream().filter(choice -> choice.id().equals(machine.recipeId())).findFirst().orElse(null);
            }
            if (stage.current == null) continue;
            var supplies = new ArrayList<BarrelBlockEntity>();
            for (var source : ordered) {
                if (source != machine && rank < 3) continue;
                var pos = source.getBlockPos().above();
                if (at(player, pos) instanceof BarrelBlockEntity barrel && barrel.canOpen(player)
                        && permits(player, STAGING, source == machine ? 1 : 3, pos, true)) supplies.add(barrel);
            }
            feed(machine, stage.current, supplies);
        }
    }

    private void feed(CraftingMachineBlockEntity machine, Choice choice, List<BarrelBlockEntity> supplies) {
        var pulls = new ArrayList<Pull>();
        var ingredients = new ArrayList<ItemStack>();
        for (var need : choice.inputs()) {
            int missing = need.count();
            var stack = need.stack().copyWithCount(missing);
            if (!machine.inputInventory().insertItem(ingredients.size(), stack, true).isEmpty()) return;
            ingredients.add(stack);
            for (var barrel : supplies) {
                for (int slot = 0; slot < barrel.getContainerSize() && missing > 0; slot++) {
                    var available = barrel.getItem(slot);
                    if (!ItemStack.isSameItemSameTags(available, stack)) continue;
                    int reserved = 0;
                    for (var pull : pulls) if (pull.barrel == barrel && pull.slot == slot) reserved += pull.amount;
                    int amount = Math.min(missing, available.getCount() - reserved);
                    if (amount <= 0) continue;
                    pulls.add(new Pull(barrel, slot, amount));
                    missing -= amount;
                }
            }
            if (missing > 0) return;
        }
        for (var pull : pulls) pull.barrel.removeItem(pull.slot, pull.amount);
        switching = true;
        try {
            for (int slot = 0; slot < ingredients.size(); slot++) machine.inputInventory().setStackInSlot(slot, ingredients.get(slot));
        } finally { switching = false; }
    }
}
