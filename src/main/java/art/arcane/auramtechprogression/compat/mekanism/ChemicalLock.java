package art.arcane.auramtechprogression.compat.mekanism;

import art.arcane.auramtechprogression.compat.mekanism.MekanistAdaptations.Perk;
import mekanism.api.Action;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.security.ISecurityUtils;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.content.network.transmitter.BoxedPressurizedTube;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.tile.transmitter.TileEntityPressurizedTube;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;

final class ChemicalLock {
    private static final String CLAMP = "AuramTubeClamp";

    static boolean tap(ServerPlayer player, TileEntityPressurizedTube tile) {
        int rank = MekanistTools.rank(player, Perk.BENCH, tile.getBlockPos());
        var off = player.getOffhandItem();
        var data = tile.getPersistentData();
        var clamp = data.getCompound(CLAMP);
        boolean mine = clamp.hasUUID("Owner") && clamp.getUUID("Owner").equals(player.getUUID());
        var tube = tile.getTransmitter();
        if (off.is(Items.IRON_BARS) && mine && MekanistAdaptations.access(player, Perk.BENCH, tile.getBlockPos())) {
            reopen(tile, clamp);
            return MekanistTools.say(player, "Tube reopened.");
        }
        if (rank == 0) return false;
        if (rank >= 2 && off.is(Items.IRON_BARS)) {
            if (!clamp.isEmpty()) return MekanistTools.say(player, "Another player clamped this tube.");
            clamp.putUUID("Owner", player.getUUID());
            for (var side : Direction.values()) clamp.putString(side.getName(), tube.getConnectionTypeRaw(side).name());
            data.put(CLAMP, clamp);
            configure(tile, null);
            return MekanistTools.say(player, "Tube isolated. Tap again with iron bars to reopen it.");
        }
        if (rank >= 3 && mine && MekanistTools.tank(player, off)) {
            for (var side : Direction.values()) if (tube.getConnectionTypeRaw(side) != ConnectionType.NONE)
                return MekanistTools.say(player, "Connections changed. Reopen and clamp the tube again.");
            if (!tube.hasTransmitterNetwork() || tube.getTransmitterNetwork().transmittersSize() != 1)
                return MekanistTools.say(player, "Wait for this tube to separate from the line.");
            var network = tube.getTransmitterNetwork();
            long moved = switch (network.getBuffer().getChemicalType()) {
                case GAS -> MekanistTools.drain(network.getGasTank(), off.getCapability(Capabilities.GAS_HANDLER).orElse(null));
                case INFUSION -> MekanistTools.drain(network.getInfusionTank(), off.getCapability(Capabilities.INFUSION_HANDLER).orElse(null));
                case SLURRY -> MekanistTools.drain(network.getSlurryTank(), off.getCapability(Capabilities.SLURRY_HANDLER).orElse(null));
                case PIGMENT -> MekanistTools.drain(network.getPigmentTank(), off.getCapability(Capabilities.PIGMENT_HANDLER).orElse(null));
            };
            boolean empty = network.isTankEmpty();
            if (empty) reopen(tile, clamp);
            return MekanistTools.say(player, "Drained " + moved + " mB. " + (empty ? "Tube reopened." : "Still clamped. Check tank type and space."));
        }
        var buffer = tube.getBufferWithFallback();
        var faults = new ArrayList<String>();
        int outlets = 0;
        for (var side : Direction.values()) {
            var edge = tile.getBlockPos().relative(side);
            if (!MekanistAdaptations.access(player, Perk.BENCH, edge)) continue;
            var other = player.level().getBlockEntity(edge);
            if (other == null || !ISecurityUtils.INSTANCE.canAccess(player, other)) continue;
            String reason = diagnose(tube, side, other);
            if (reason != null) faults.add(side.getName() + ": " + reason);
            else if (tube.getConnectionTypeRaw(side) != ConnectionType.PULL) outlets++;
        }
        if (outlets == 0) faults.add("no open outlet");
        var amount = buffer.isEmpty() ? "No chemical in the tube" : buffer.getChemicalStack().getAmount() + " mB " + buffer.getTextComponent().getString();
        return MekanistTools.say(player, amount + ". " + (faults.isEmpty() ? "Local connections open." : String.join("; ", faults) + "."));
    }

    private static String diagnose(BoxedPressurizedTube tube, Direction side, BlockEntity other) {
        var mode = tube.getConnectionTypeRaw(side);
        if (mode == ConnectionType.NONE) return "closed";
        var face = side.getOpposite();
        if (other instanceof TileEntityPressurizedTube next) {
            if (next.getTransmitter().getConnectionTypeRaw(face) == ConnectionType.NONE) return "closed on the next tube";
            return tube.isValidTransmitter(next, side) ? null : "incompatible chemicals";
        }
        if (mode == ConnectionType.PULL) return tube.isValidAcceptor(other, side) ? null : "no chemical supply";
        if (tube.getBufferWithFallback().isEmpty()) return tube.isValidAcceptor(other, side) ? null : "no chemical port";
        return switch (tube.getBufferWithFallback().getChemicalType()) {
            case GAS -> check(other.getCapability(Capabilities.GAS_HANDLER, face).orElse(null), tube.getGasTanks(null).get(0).getStack());
            case INFUSION -> check(other.getCapability(Capabilities.INFUSION_HANDLER, face).orElse(null), tube.getInfusionTanks(null).get(0).getStack());
            case SLURRY -> check(other.getCapability(Capabilities.SLURRY_HANDLER, face).orElse(null), tube.getSlurryTanks(null).get(0).getStack());
            case PIGMENT -> check(other.getCapability(Capabilities.PIGMENT_HANDLER, face).orElse(null), tube.getPigmentTanks(null).get(0).getStack());
        };
    }

    private static <Kind extends Chemical<Kind>, Stack extends ChemicalStack<Kind>> String check(IChemicalHandler<Kind, Stack> handler, Stack stack) {
        if (handler == null) return "no matching port";
        if (handler.insertChemical(stack, Action.SIMULATE).getAmount() < stack.getAmount()) return null;
        for (int slot = 0; slot < handler.getTanks(); slot++) {
            var stored = handler.getChemicalInTank(slot);
            if (!stored.isEmpty() && stored.isTypeEqual(stack) && stored.getAmount() == handler.getTankCapacity(slot)) return "tank full";
        }
        return "input closed or chemical mismatch";
    }

    private static void reopen(TileEntityPressurizedTube tile, CompoundTag saved) {
        tile.getPersistentData().remove(CLAMP);
        configure(tile, saved);
    }

    private static void configure(TileEntityPressurizedTube tile, CompoundTag saved) {
        var tube = tile.getTransmitter();
        for (var side : Direction.values()) {
            var mode = saved == null ? ConnectionType.NONE : ConnectionType.valueOf(saved.getString(side.getName()));
            if (saved != null && tube.getConnectionTypeRaw(side) != ConnectionType.NONE) continue;
            tube.setConnectionTypeRaw(side, mode);
            tube.onModeChange(side);
        }
        tube.refreshConnections();
        tube.notifyTileChange();
        tile.sendUpdatePacket();
    }
}
