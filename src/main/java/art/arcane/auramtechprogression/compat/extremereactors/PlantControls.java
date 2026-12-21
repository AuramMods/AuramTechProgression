package art.arcane.auramtechprogression.compat.extremereactors;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismAdaptations.Perk;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.MultiblockReactor;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.part.ReactorPowerTapEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.MultiblockTurbine;
import it.zerono.mods.zerocore.lib.multiblock.IMultiblockPart;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.minecraftforge.eventbus.api.Event;

import java.util.Map;
import java.util.WeakHashMap;

final class PlantControls {
    record Link<T>(BlockEntity part, T machine) {
        int rank(ServerPlayer actor, Perk perk) {
            return permitted(actor, part, perk) && controller(part) == machine && ExtremismProgress.operator(machine) == actor
                    ? ExtremismAdaptations.benefit(actor, perk) : 0;
        }
    }

    private static final class Alarm {
        final Link<MultiblockReactor> link;
        final int threshold;
        boolean ringing;

        Alarm(Link<MultiblockReactor> link, int threshold) {
            this.link = link;
            this.threshold = threshold;
        }
    }

    private static final Map<ServerPlayer, Alarm> alarms = new WeakHashMap<>();
    private static final Map<MultiblockReactor, Integer> readings = new WeakHashMap<>();

    static Object controller(BlockEntity part) {
        return part instanceof IMultiblockPart<?> component ? component.getMultiblockController().orElse(null) : null;
    }

    static boolean permitted(ServerPlayer player, BlockEntity part, Perk perk) {
        return part != null && !part.isRemoved() && player.level() == part.getLevel()
                && ExtremismAdaptations.access(player, perk, part.getBlockPos());
    }

    static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    static void tap(LeftClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0) || !player.level().hasChunkAt(event.getPos())) return;
        var part = player.level().getBlockEntity(event.getPos());
        if (part == null) return;
        var held = player.getMainHandItem();
        var machine = controller(part);
        if (machine instanceof MultiblockReactor reactor && held.is(Items.CLOCK)) {
            if (read(player, new Link<>(part, reactor))) event.setCanceled(true);
        } else if (part instanceof ReactorPowerTapEntity tap && machine instanceof MultiblockReactor reactor) {
            if (IslandGrid.mark(player, tap, reactor)) event.setCanceled(true);
        } else if (machine instanceof MultiblockTurbine turbine && !player.getOffhandItem().is(Items.ICE)) {
            if (Freewheel.tap(player, new Link<>(part, turbine))) event.setCanceled(true);
        } else if (held.is(Items.BUCKET) && player.getOffhandItem().is(Items.ICE)) {
            if (CoolantReserve.tap(player, part, event.getFace())) event.setCanceled(true);
        } else if (FuelCycle.tap(player, part, event.getFace())) event.setCanceled(true);
    }

    private static boolean read(ServerPlayer player, Link<MultiblockReactor> link) {
        int rank = link.rank(player, Perk.METERING);
        if (rank == 0) return false;
        var machine = link.machine;
        int heat = (int) machine.getFuelHeatValue().getAsDouble();
        var previous = readings.put(machine, heat);
        String trend = previous == null ? "" : heat > previous ? " rising" : heat < previous ? " falling" : " steady";
        say(player, "Fuel: " + machine.getFuelAmount() + " mB. Waste: " + machine.getWasteAmount() + " mB. Fuel heat: " + heat + " °C" + trend + ".");
        if (rank >= 2 && player.getOffhandItem().is(Items.BELL)) {
            var old = alarms.remove(player);
            if (old != null && old.link.machine == machine) say(player, "Heat alarm off.");
            else {
                var alarm = new Alarm(link, (heat / 100 + 1) * 100);
                alarms.put(player, alarm);
                say(player, "Heat alarm set for " + alarm.threshold + " °C.");
            }
        }
        return true;
    }

    static void emergency(RightClickItem event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !player.isSecondaryUseActive()
                || event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().is(Items.BELL)) return;
        var alarm = alarms.get(player);
        if (alarm == null || !alarm.ringing || alarm.link.rank(player, Perk.METERING) < 3) return;
        var machine = alarm.link.machine;
        for (var pos : machine.getControlRodLocations()) if (!ExtremismAdaptations.access(player, Perk.METERING, pos)) return;
        machine.setControlRodsInsertionRatio(100);
        machine.setMachineActive(false);
        int inserted = 0;
        for (int index = 0; index < machine.getControlRodsCount(); index++) {
            if (machine.getControlRodByIndex(index).filter(rod -> rod.getInsertionRatio() == 100).isPresent()) inserted++;
        }
        say(player, (machine.isMachineActive() ? "Shutdown failed. " : "Reactor stopped. ") + inserted + "/" + machine.getControlRodsCount() + " rods fully inserted.");
        alarms.remove(player);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        FuelCycle.tick(player);
        CoolantReserve.tick(player);
        IslandGrid.tick(player);
        Freewheel.tick(player);
        var alarm = alarms.get(player);
        if (alarm == null) return;
        if (alarm.link.rank(player, Perk.METERING) < 2) alarms.remove(player);
        else if (!alarm.ringing && alarm.link.machine.getFuelHeatValue().getAsDouble() >= alarm.threshold) {
            alarm.ringing = true;
            player.playNotifySound(SoundEvents.BELL_BLOCK, player.getSoundSource(), 1, .7f);
            say(player, "Heat alarm at " + alarm.link.part.getBlockPos().toShortString() + ": fuel reached " + alarm.threshold + " °C.");
        } else if (alarm.link.machine.getFuelHeatValue().getAsDouble() < alarm.threshold) alarm.ringing = false;
    }

    static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        alarms.remove(player);
        IslandGrid.clear(player);
        Freewheel.clear(player);
        FuelCycle.clear(player);
        CoolantReserve.clear(player);
    }
}
