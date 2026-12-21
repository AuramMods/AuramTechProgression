package art.arcane.auramtechprogression.compat.mekanism;

import art.arcane.auramtechprogression.compat.mekanism.MekanistAdaptations.Perk;
import mekanism.api.Action;
import mekanism.api.chemical.infuse.IInfusionHandler;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityMetallurgicInfuserFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

public final class InfusionTap {
    private record Rack(TileEntityMetallurgicInfuserFactory factory, Map<Integer, UUID> lanes) {}
    private static final Map<Player, Rack> racks = new HashMap<>();
    private static final String KEY = "AuramCartridge";

    private static IInfusionHandler contents(ItemStack tank) {
        return tank.getCapability(Capabilities.INFUSION_HANDLER).orElse(null);
    }

    static boolean tap(ServerPlayer player, TileEntityMekanism machine) {
        int rank = MekanistTools.rank(player, Perk.WINDING, machine.getBlockPos());
        if (rank == 0 || !MekanistTools.owns(player, machine)) return false;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        var tank = contents(main);
        if (tank == null) return false;
        if (rank >= 3 && off.is(Items.STICK) && machine instanceof TileEntityMetallurgicInfuserFactory factory) {
            int lane = off.getCount() - 1;
            if (lane >= factory.tier.processes || factory.isSorting()) return MekanistTools.say(player, "Turn off sorting and use one stick per lane number.");
            var rack = racks.compute(player, (actor, old) -> old != null && old.factory == factory ? old : new Rack(factory, new HashMap<>()));
            if (rack.lanes.remove(lane) != null) return MekanistTools.say(player, "Lane " + (lane + 1) + " unlinked.");
            var tag = main.getOrCreateTag();
            if (!tag.hasUUID(KEY)) tag.putUUID(KEY, UUID.randomUUID());
            rack.lanes.put(lane, tag.getUUID(KEY));
            return MekanistTools.say(player, "Lane " + (lane + 1) + " linked. Keep this tank in your pack.");
        }
        var buffer = machine.getInfusionTanks(null).get(0);
        var incoming = tank.extractChemical(buffer.getCapacity(), Action.SIMULATE);
        if (incoming.isEmpty()) {
            long moved = MekanistTools.drain(buffer, tank);
            return MekanistTools.say(player, moved > 0 ? "Saved " + moved + " mB of infusion." : "Check the infusion and tank space.");
        }
        if (rank < 2 || !buffer.isValid(incoming)) return false;
        if (!buffer.isEmpty()) {
            var spare = MekanistTools.tank(player, off) ? contents(off) : null;
            if (spare == null || !spare.insertChemical(buffer.getStack(), Action.SIMULATE).isEmpty())
                return MekanistTools.say(player, "Hold a spare tank offhand with room for the whole buffer.");
            MekanistTools.drain(buffer, spare);
            if (!buffer.isEmpty()) return true;
        }
        buffer.setStack(tank.extractChemical(incoming.getAmount(), Action.EXECUTE));
        return MekanistTools.say(player, "Loaded " + buffer.getStored() + " mB of infusion.");
    }

    public static boolean process(TileEntityMetallurgicInfuserFactory factory, int lane, BooleanSupplier run) {
        if (racks.isEmpty()) return run.getAsBoolean();
        var player = MekanistProgress.owner(factory);
        var rack = racks.get(player);
        if (rack == null || rack.factory != factory || !rack.lanes.containsKey(lane)) return run.getAsBoolean();
        if (factory.isSorting() || !MekanistTools.owns(player, factory) || MekanistTools.rank(player, Perk.WINDING, factory.getBlockPos()) < 3) {
            clear(player);
            return run.getAsBoolean();
        }
        var buffer = factory.getInfusionTank();
        for (var stack : player.getInventory().items) {
            if (!stack.hasTag() || !stack.getTag().hasUUID(KEY) || !stack.getTag().getUUID(KEY).equals(rack.lanes.get(lane))
                    || !MekanistTools.tank(player, stack)) continue;
            var cartridge = contents(stack);
            if (cartridge == null) return false;
            var offer = cartridge.extractChemical(buffer.getCapacity(), Action.SIMULATE);
            if (offer.isEmpty() || !buffer.isValid(offer)) return false;
            var shared = buffer.getStack().copy();
            long before = offer.getAmount();
            buffer.setStack(offer);
            try {
                return run.getAsBoolean();
            } finally {
                long used = before - buffer.getStored();
                buffer.setStack(shared);
                if (used > 0) cartridge.extractChemical(used, Action.EXECUTE);
            }
        }
        return false;
    }

    static void clear(Player player) {
        racks.remove(player);
    }
}
