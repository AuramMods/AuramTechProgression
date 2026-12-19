package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;
import org.cyclops.integrateddynamics.blockentity.BlockEntityDryingBasin;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalDryingBasin;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalSqueezer;
import org.cyclops.integrateddynamics.blockentity.BlockEntitySqueezer;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityMechanicalMachine;

import java.util.UUID;
import java.util.WeakHashMap;

public final class IntegratorMachines {
    // Temporary claims follow the loaded native input instance, never another block at the same position.
    private static final WeakHashMap<BlockEntity, Input> INPUTS = new WeakHashMap<>();
    private static final WeakHashMap<BlockEntityDryingBasin, ItemStack> BASIN_OUTPUTS = new WeakHashMap<>();

    private IntegratorMachines() {}

    public static void landed(Player actor, BlockEntitySqueezer press) {
        if (actor instanceof ServerPlayer player && GameplaySkillXp.eligible(player) && press.getCurrentRecipe().isPresent()) {
            claim(player, press, press.getInventory().getItem(0), FluidStack.EMPTY);
        }
    }

    public static ServerPlayer pressContributor(BlockEntitySqueezer press) {
        return contributor(press, press.getInventory().getItem(0), FluidStack.EMPTY);
    }

    public static void manualPressed(BlockEntitySqueezer press, ServerPlayer player) {
        INPUTS.remove(press);
        IntegratorProgress.work(player, "batch/manual_press", 11, "pressing", 2, 28);
    }

    public static void poured(Player actor, BlockEntity basin, int previousAmount) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player)) return;
        FluidStack fluid;
        ItemStack item;
        int progress;
        if (basin instanceof BlockEntityDryingBasin manual) {
            fluid = manual.getTank().getFluid();
            item = manual.getInventory().getItem(0);
            progress = manual.getProgress();
        } else if (basin instanceof BlockEntityMechanicalDryingBasin mechanical) {
            fluid = mechanical.getTankInput().getFluid();
            item = mechanical.getInventory().getItem(mechanical.getInputSlots()[0]);
            progress = mechanical.getProgress();
        } else {
            return;
        }
        if (fluid.getAmount() <= previousAmount) return;
        var previous = INPUTS.remove(basin);
        if (progress <= 0 && item.isEmpty() && (previousAmount == 0 || previous != null
                && previous.owner.equals(player.getUUID()) && previous.fluidCopy.getAmount() == previousAmount
                && previous.fluid == fluid)) {
            claim(player, basin, item, fluid);
        }
    }

    public static void collected(Player actor, BlockEntityDryingBasin basin, ItemStack before) {
        if (actor instanceof ServerPlayer player && GameplaySkillXp.eligible(player)
                && before != null && !before.isEmpty() && basin.getInventory().getItem(0).isEmpty()
                && BASIN_OUTPUTS.get(basin) == before) {
            BASIN_OUTPUTS.remove(basin);
            IntegratorProgress.work(player, "batch/manual_basin", 12, "drying", 0, 0);
        }
    }

    public static ServerPlayer manualBasinContributor(BlockEntityDryingBasin basin) {
        return contributor(basin, basin.getInventory().getItem(0), basin.getTank().getFluid());
    }

    public static int manualDuration(BlockEntityDryingBasin basin, int duration) {
        int percent = IntegratorAdaptations.benefit(manualBasinContributor(basin), IntegratorAdaptations.Perk.RESIN);
        return scale(duration, percent);
    }

    public static void manualCasted(BlockEntityDryingBasin basin, ServerPlayer player) {
        INPUTS.remove(basin);
        ItemStack output = basin.getInventory().getItem(0);
        if (output.isEmpty()) BASIN_OUTPUTS.remove(basin);
        else BASIN_OUTPUTS.put(basin, output);
        if (player != null) IntegratorProgress.work(player, "batch/manual_basin", 12, "drying", 2, 26);
    }

    static void loadedPress(ServerPlayer player, BlockEntityMechanicalSqueezer press, ItemStack before) {
        ItemStack item = press.getInventory().getItem(press.getInputSlots()[0]);
        if (!GameplaySkillXp.eligible(player) || ItemStack.matches(item, before)) return;
        INPUTS.remove(press);
        if (before.isEmpty() && !item.isEmpty() && press.getProgress() <= 0) {
            claim(player, press, item, FluidStack.EMPTY);
        }
    }

    public static ServerPlayer poweredContributor(BlockEntityMechanicalMachine<?, ?> machine) {
        var item = machine.getInventory().getItem(0);
        var fluid = machine instanceof BlockEntityMechanicalDryingBasin basin ? basin.getTankInput().getFluid() : FluidStack.EMPTY;
        return contributor(machine, item, fluid);
    }

    public static int poweredEnergy(BlockEntityMechanicalMachine<?, ?> machine, int rate) {
        int percent = IntegratorAdaptations.benefit(poweredContributor(machine), IntegratorAdaptations.Perk.DRIVES);
        return scale(rate, percent);
    }

    public static int poweredDuration(BlockEntityMechanicalMachine<?, ?> machine, int duration) {
        int percent = IntegratorAdaptations.benefit(poweredContributor(machine), IntegratorAdaptations.Perk.STROKES);
        return scale(duration, percent);
    }

    public static void poweredFinished(BlockEntityMechanicalMachine<?, ?> machine, ServerPlayer player) {
        INPUTS.remove(machine);
        if (player == null) return;
        String proof = machine instanceof BlockEntityMechanicalSqueezer ? "batch/powered_press" : "batch/powered_basin";
        IntegratorProgress.work(player, proof, 16, "powered", 3, 32);
    }

    private static int scale(int value, int percent) {
        return value <= 0 || percent <= 0 ? value : (int) ((value * (long) percent + 99) / 100);
    }

    private static void claim(ServerPlayer player, BlockEntity station, ItemStack item, FluidStack fluid) {
        INPUTS.put(station, new Input(player.getUUID(), item, item.copy(), fluid, fluid.copy()));
    }

    private static ServerPlayer contributor(BlockEntity station, ItemStack item, FluidStack fluid) {
        if (station.isRemoved() || station.getLevel() == null || station.getLevel().isClientSide()) return null;
        var input = INPUTS.get(station);
        if (input == null) return null;
        if ((!item.isEmpty() && item != input.item) || !ItemStack.matches(item, input.itemCopy)
                || (!fluid.isEmpty() && fluid != input.fluid) || !fluid.isFluidStackIdentical(input.fluidCopy)) {
            INPUTS.remove(station);
            return null;
        }
        var server = station.getLevel().getServer();
        var player = server == null ? null : server.getPlayerList().getPlayer(input.owner);
        return GameplaySkillXp.eligible(player) && player.level() == station.getLevel()
                && player.distanceToSqr(station.getBlockPos().getCenter()) <= 256.0 ? player : null;
    }

    private record Input(UUID owner, ItemStack item, ItemStack itemCopy, FluidStack fluid, FluidStack fluidCopy) {}
}
