package art.arcane.auramtechprogression.compat.mekanism;

import art.arcane.auramtechprogression.compat.mekanism.MekanistAdaptations.Perk;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.recipe.MekanismRecipeType;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityChemicalInjectionChamber;
import mekanism.common.tile.machine.TileEntityCrusher;
import mekanism.common.tile.machine.TileEntityEnergizedSmelter;
import mekanism.common.tile.machine.TileEntityEnrichmentChamber;
import mekanism.common.tile.machine.TileEntityPurificationChamber;
import mekanism.common.tile.prefab.TileEntityAdvancedElectricMachine;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.Tags;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

final class OrePassport {
    private enum Stage {
        INJECT("Chemical Injection Chamber", TileEntityChemicalInjectionChamber.class),
        PURIFY("Purification Chamber", TileEntityPurificationChamber.class),
        CRUSH("Crusher", TileEntityCrusher.class),
        ENRICH("Enrichment Chamber", TileEntityEnrichmentChamber.class),
        SMELT("Energized Smelter", TileEntityEnergizedSmelter.class);

        final String name;
        final Class<? extends TileEntityMekanism> machine;

        Stage(String name, Class<? extends TileEntityMekanism> machine) {
            this.name = name;
            this.machine = machine;
        }

        Step lookup(Level level, ItemStack stack) {
            if (this == INJECT || this == PURIFY) {
                var type = this == INJECT ? MekanismRecipeType.INJECTING : MekanismRecipeType.PURIFYING;
                var recipe = type.findFirst(level, candidate -> candidate.getItemInput().test(stack));
                if (recipe == null || recipe.getChemicalInput().getRepresentations().isEmpty()) return null;
                var gas = recipe.getChemicalInput().getRepresentations().get(0);
                return new Step(this, recipe.getItemInput().getMatchingInstance(stack), recipe.getOutput(stack, gas), gas);
            }
            var type = switch (this) {
                case CRUSH -> MekanismRecipeType.CRUSHING;
                case ENRICH -> MekanismRecipeType.ENRICHING;
                default -> MekanismRecipeType.SMELTING;
            };
            var recipe = type.findFirst(level, candidate -> candidate.test(stack));
            return recipe == null ? null : new Step(this, recipe.getInput().getMatchingInstance(stack), recipe.getOutput(stack), GasStack.EMPTY);
        }
    }

    private record Step(Stage stage, ItemStack input, ItemStack output, GasStack gas) {
        String problem(TileEntityMekanism tile) {
            if (!gas.isEmpty()) {
                var tank = ((TileEntityAdvancedElectricMachine) tile).gasTank;
                if (!tank.isTypeEqual(gas) || tank.getStored() < gas.getAmount()) return "needs " + gas.getType().getTextComponent().getString();
            }
            if (!MekanismUtils.canFunction(tile)) return "stopped by redstone";
            if (tile.getEnergyContainers(null).get(0) instanceof MachineEnergyContainer<?> power
                    && power.getEnergy().smallerThan(power.getEnergyPerTick())) return "needs power";
            if (!slot(tile, OutputInventorySlot.class).insertItem(output, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) return "output full or blocked";
            if (!slot(tile, InputInventorySlot.class).insertItem(input, Action.SIMULATE, AutomationType.MANUAL).isEmpty()) return "input blocked";
            return null;
        }
    }

    private static IInventorySlot slot(TileEntityMekanism machine, Class<?> kind) {
        return machine.getInventorySlots(null).stream().filter(kind::isInstance).findFirst().orElseThrow();
    }

    private static List<TileEntityMekanism> nearby(ServerPlayer player, BlockPos center) {
        var machines = new ArrayList<TileEntityMekanism>();
        var level = player.serverLevel();
        for (int column = (center.getX() - 8) >> 4; column <= (center.getX() + 8) >> 4; column++) {
            for (int row = (center.getZ() - 8) >> 4; row <= (center.getZ() + 8) >> 4; row++) {
                var chunk = level.getChunkSource().getChunkNow(column, row);
                if (chunk == null) continue;
                for (var tile : chunk.getBlockEntities().values()) {
                    if (tile instanceof TileEntityMekanism machine && center.distSqr(tile.getBlockPos()) <= 64
                            && MekanistTools.owns(player, machine) && MekanistAdaptations.access(player, Perk.FEED, tile.getBlockPos())) machines.add(machine);
                }
            }
        }
        machines.sort(Comparator.comparingDouble(machine -> center.distSqr(machine.getBlockPos())));
        return machines;
    }

    static boolean tap(ServerPlayer player, TileEntityMekanism machine) {
        var ore = player.getOffhandItem();
        if (!ore.is(Tags.Items.ORES) && !ore.is(Tags.Items.RAW_MATERIALS)) return false;
        int rank = MekanistTools.rank(player, Perk.FEED, machine.getBlockPos());
        if (rank == 0 || !MekanistTools.owns(player, machine)) return false;
        boolean send = rank >= 3 && player.getMainHandItem().is(Items.CLOCK);
        var machines = rank >= 2 ? nearby(player, machine.getBlockPos()) : List.<TileEntityMekanism>of();
        for (var start : List.of(Stage.INJECT, Stage.PURIFY, Stage.ENRICH, Stage.SMELT)) {
            var route = new ArrayList<Step>();
            var input = ore;
            for (var stage : Stage.values()) {
                if (stage.ordinal() < start.ordinal()) continue;
                var step = stage.lookup(player.level(), input);
                if (step == null) break;
                route.add(step);
                input = step.output;
            }
            if (route.isEmpty() || route.get(route.size() - 1).stage != Stage.SMELT) continue;
            String trace = route.stream().map(step -> step.stage.name).collect(Collectors.joining(" → "));
            if (rank == 1) return MekanistTools.say(player, trace + " → " + input.getHoverName().getString());
            TileEntityMekanism first = null;
            String stopped = null;
            for (var step : route) {
                String reason = "not found";
                for (var tile : machines) if (step.stage.machine.isInstance(tile)) {
                    reason = step.problem(tile);
                    if (reason == null) {
                        if (first == null) first = tile;
                        break;
                    }
                }
                if (reason != null) {
                    stopped = step.stage.name + ": " + reason;
                    break;
                }
            }
            MekanistTools.say(player, trace + ". " + (stopped == null ? "Ready." : stopped + "."));
            if (!send && stopped == null) return true;
            if (!send) continue;
            if (stopped != null || first == null) continue;
            int count = route.get(0).input.getCount();
            var left = slot(first, InputInventorySlot.class).insertItem(ore.copyWithCount(count), Action.EXECUTE, AutomationType.MANUAL);
            ore.shrink(count - left.getCount());
            return MekanistTools.say(player, "Sent " + (count - left.getCount()) + " to " + route.get(0).stage.name + ".");
        }
        return MekanistTools.say(player, "No working route. Check the ore and batch size.");
    }
}
