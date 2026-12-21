package art.arcane.auramtechprogression.compat.projecte;

import art.arcane.aurameconomy.compat.projecte.ThermalEmcMachine;
import art.arcane.aurameconomy.emc.EmcEconomy;
import art.arcane.auramtechprogression.compat.thermal.HeatReservoir;
import moze_intel.projecte.gameObjs.block_entities.DMFurnaceBlockEntity;
import moze_intel.projecte.gameObjs.block_entities.EmcBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.math.BigDecimal;
import java.math.BigInteger;

import static art.arcane.auramtechprogression.compat.projecte.Alchemy.tell;
import static art.arcane.auramtechprogression.compat.projecte.EquivalenceAdaptations.Perk.HEAT;

public final class HeatSink {
    private static final String AUTO = "auram.heat_cutoff";
    private static final BigInteger UNITS = BigInteger.valueOf(2000);

    private HeatSink() {}

    static String format(long value) {
        return BigDecimal.valueOf(value).divide(BigDecimal.valueOf(EmcEconomy.precision()), java.math.MathContext.DECIMAL128)
                .stripTrailingZeros().toPlainString() + " EMC";
    }

    static void use(ServerPlayer player, BlockPos pos) {
        if (!(player.level().getBlockEntity(pos) instanceof EmcBlockEntity machine) || EquivalenceProgress.owner(machine) != player) return;
        var off = player.getOffhandItem();
        int rank = EquivalenceAdaptations.rank(player, HEAT);
        if (machine instanceof DMFurnaceBlockEntity furnace && rank >= 2 && HeatReservoir.accepts(off)) {
            int stored = HeatReservoir.stored(off);
            int moved = fill(furnace, stored);
            HeatReservoir.set(off, stored - moved);
            tell(player, "Unloaded " + moved + " burn ticks.");
        } else if (machine instanceof ThermalEmcMachine) {
            if (rank >= 3 && off.is(Items.REDSTONE_TORCH)) {
                var data = machine.getPersistentData();
                boolean enabled = !data.getBoolean(AUTO);
                data.putBoolean(AUTO, enabled);
                machine.setChanged();
                tell(player, enabled ? "Cutoff armed. Keep a furnace nearby." : "Cutoff disabled.");
            } else {
                var transfer = drain(player, machine, rank >= 2 && HeatReservoir.accepts(off));
                tell(player, "Transferred " + transfer.moved + " burn ticks at 100 heat each.");
            }
        }
    }

    public static boolean blocked(EmcBlockEntity source) {
        if (!source.getPersistentData().getBoolean(AUTO)) return false;
        var owner = EquivalenceProgress.owner(source);
        return owner != null && EquivalenceAdaptations.permits(owner, HEAT, 3, source.getBlockPos(), true)
                && drain(owner, source, false).full;
    }

    private static int fill(DMFurnaceBlockEntity furnace, int available) {
        if (furnace.getStoredEmc() > 0 || !furnace.getFuel().getStackInSlot(0).isEmpty()) return 0;
        int existing = Math.max(0, furnace.furnaceBurnTime);
        int moved = Math.min(available, Math.max(0, HeatReservoir.CAPACITY - existing));
        if (moved > 0) {
            furnace.currentItemBurnTime = furnace.furnaceBurnTime = existing + moved;
            furnace.markDirty(false);
        }
        return moved;
    }

    private record Transfer(int moved, boolean full) {}

    private static Transfer drain(ServerPlayer owner, EmcBlockEntity source, boolean portable) {
        if (!(source instanceof ThermalEmcMachine hot)) return new Transfer(0, false);
        var heat = hot.auram$machineHeat();
        var thermals = heat.thermals();
        int available = thermals.heatUnits().divide(UNITS).min(BigInteger.valueOf(HeatReservoir.CAPACITY)).intValue();
        int moved = 0;
        boolean space = false;
        if (portable) {
            var reservoir = owner.getOffhandItem();
            int stored = HeatReservoir.stored(reservoir);
            moved = Math.min(available, HeatReservoir.CAPACITY - stored);
            if (moved > 0) HeatReservoir.set(reservoir, stored + moved);
        } else {
            for (Direction side : Direction.values()) {
                var pos = source.getBlockPos().relative(side);
                if (Alchemy.permitted(owner, pos, true) && owner.level().getBlockEntity(pos) instanceof DMFurnaceBlockEntity furnace
                        && EquivalenceProgress.owner(furnace) == owner && EquivalenceAdaptations.permits(owner, HEAT, 1, pos, true)) {
                    moved += fill(furnace, available - moved);
                    if (furnace.furnaceBurnTime < HeatReservoir.CAPACITY && furnace.getStoredEmc() == 0
                            && furnace.getFuel().getStackInSlot(0).isEmpty()) space = true;
                }
            }
        }
        if (moved > 0) {
            thermals.restore(thermals.heatUnits().subtract(UNITS.multiply(BigInteger.valueOf(moved))), thermals.cooling(),
                    thermals.burnProgress(), thermals.overheated());
            heat.updateEffects(source);
            source.markDirty(false);
        }
        return new Transfer(moved, !portable && !space);
    }
}
