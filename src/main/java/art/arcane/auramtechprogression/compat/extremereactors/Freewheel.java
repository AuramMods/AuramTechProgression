package art.arcane.auramtechprogression.compat.extremereactors;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismAdaptations.Perk;
import art.arcane.auramtechprogression.compat.extremereactors.PlantControls.Link;
import it.zerono.mods.extremereactors.gamecontent.multiblock.common.FluidType;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.ITurbineReader;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.MultiblockTurbine;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.TurbineData;
import it.zerono.mods.zerocore.lib.data.stack.OperationMode;
import it.zerono.mods.zerocore.lib.energy.EnergySystem;
import it.zerono.mods.zerocore.lib.energy.WideEnergyBuffer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.Map;
import java.util.WeakHashMap;

public final class Freewheel {
    private static final Map<ServerPlayer, Freewheel> controls = new WeakHashMap<>();
    private Link<MultiblockTurbine> coast;
    private Link<MultiblockTurbine> burst;
    private long burstExpiry;
    private Link<MultiblockTurbine> first;
    private Link<MultiblockTurbine> second;

    static boolean tap(ServerPlayer player, Link<MultiblockTurbine> link) {
        int rank = link.rank(player, Perk.INDUCTION);
        if (rank == 0) return false;
        var held = player.getMainHandItem();
        var plan = controls.computeIfAbsent(player, ignored -> new Freewheel());
        if (held.is(Items.CLOCK)) {
            plan.coast = plan.coast != null && plan.coast.machine() == link.machine() ? null : link;
            PlantControls.say(player, plan.coast == null ? "Coasting off." : "Coasting when steam runs out.");
        } else if (rank >= 2 && held.is(Items.REDSTONE)) {
            if (link.machine().getRotorSpeed() <= 0) PlantControls.say(player, "The rotor has stopped.");
            else {
                plan.burst = link;
                plan.burstExpiry = player.level().getGameTime() + 2;
            }
        } else if (rank == 3 && held.is(Items.BUCKET)) {
            if (plan.first == null) {
                plan.first = link;
                PlantControls.say(player, "Tap the second turbine.");
            } else if (plan.first.machine() == link.machine() || plan.second != null) {
                plan.first = plan.second = null;
                PlantControls.say(player, "Steam sharing stopped.");
            } else {
                plan.second = link;
                PlantControls.say(player, "Sharing steam with the slower turbine.");
            }
        } else return false;
        return true;
    }

    static void clear(ServerPlayer player) {
        controls.remove(player);
    }

    static void tick(ServerPlayer player) {
        var plan = controls.get(player);
        if (plan == null) return;
        if (plan.coast != null && plan.coast.rank(player, Perk.INDUCTION) == 0) plan.coast = null;
        if (plan.burst != null && plan.burst.rank(player, Perk.INDUCTION) < 2) plan.burst = null;
        if (plan.first == null) return;
        if (plan.first.rank(player, Perk.INDUCTION) < 3 || plan.second != null && plan.second.rank(player, Perk.INDUCTION) < 3) {
            plan.first = plan.second = null;
            return;
        }
        if (plan.second == null) return;
        var left = plan.first.machine();
        var right = plan.second.machine();
        if (!left.isMachineActive() || !right.isMachineActive() || left.getRotorSpeed() == right.getRotorSpeed()) return;
        var faster = left.getRotorSpeed() > right.getRotorSpeed() ? left : right;
        var slower = faster == left ? right : left;
        int amount = Math.min(2000, (faster.getVaporAmount() - slower.getVaporAmount()) / 2);
        if (amount <= 0) return;
        var tank = faster.getFluidContainer();
        var inlet = slower.getGasHandler().orElseThrow();
        var offered = tank.extract(FluidType.Gas, amount, OperationMode.Simulate);
        int allowed = inlet.fill(offered, FluidAction.SIMULATE);
        if (allowed > 0) inlet.fill(tank.extract(FluidType.Gas, allowed, OperationMode.Execute), FluidAction.EXECUTE);
    }

    public static boolean coast(ITurbineReader turbine, TurbineData data, WideEnergyBuffer buffer) {
        if (controls.isEmpty()) return false;
        var player = ExtremismProgress.operator(turbine);
        var plan = controls.get(player);
        if (plan == null) return false;
        if (plan.burst != null && plan.burst.machine() == turbine) {
            var request = plan.burst;
            plan.burst = null;
            if (player.level().getGameTime() <= plan.burstExpiry && request.rank(player, Perk.INDUCTION) >= 2 && data.getCoilSize() > 0) {
                long room = buffer.getCapacity(EnergySystem.ForgeEnergy).subtract(buffer.getEnergyStored()).getIntegerPart();
                int amount = Math.min((int) data.getRotorEnergy(), (int) Math.min(room, 10000));
                if (amount > 0) {
                    data.changeRotorEnergy(-amount);
                    buffer.grow(amount);
                    PlantControls.say(player, "Rotor delivered " + amount + " FE.");
                } else PlantControls.say(player, "No spin or no space for power.");
            }
        }
        if (plan.coast == null || plan.coast.machine() != turbine || turbine.getVaporAmount() > 0
                || plan.coast.rank(player, Perk.INDUCTION) == 0) return false;
        if (player.tickCount % 20 == 0 && data.getRotorEnergy() > 0) {
            double drag = data.getFrictionalDrag() + turbine.getRotorSpeed() * data.getBladeDrag();
            int seconds = (int) Math.ceil(data.getRotorEnergy() / Math.max(.001, drag * 20));
            player.displayClientMessage(Component.literal("Coasting: about " + seconds + " s of spin at current drag."), true);
        }
        return true;
    }
}
