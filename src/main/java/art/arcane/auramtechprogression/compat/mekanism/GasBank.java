package art.arcane.auramtechprogression.compat.mekanism;

import art.arcane.auramtechprogression.compat.mekanism.MekanistAdaptations.Perk;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.security.ISecurityUtils;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.tile.machine.TileEntityElectrolyticSeparator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.util.UUID;

final class GasBank {
    private static final String LINE = "AuramGasLine";
    private static final String RIGHT = "AuramRightOutlet";
    private static final String GAS = "AuramStoredGas";

    static boolean tap(ServerPlayer player, BlockPos pos, TileEntityElectrolyticSeparator separator) {
        int rank = MekanistTools.rank(player, Perk.MANIFOLD, pos);
        if (rank == 0) return false;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        var tank = main.getCapability(Capabilities.GAS_HANDLER).orElse(null);
        if (tank == null) return false;
        if (rank >= 2 && !off.isEmpty() && !off.is(Items.TORCH) && !off.is(Items.LEVER)) {
            var gear = off.getCapability(Capabilities.GAS_HANDLER).orElse(null);
            if (gear == null || !ISecurityUtils.INSTANCE.canAccess(player, off)) return false;
            var offer = tank.extractChemical(Long.MAX_VALUE, Action.SIMULATE);
            long amount = offer.getAmount() - gear.insertChemical(offer, Action.SIMULATE).getAmount();
            if (amount <= 0) return MekanistTools.say(player, "Check the gas type and space in your gear.");
            var left = gear.insertChemical(tank.extractChemical(amount, Action.EXECUTE), Action.EXECUTE);
            if (!left.isEmpty()) tank.insertChemical(left, Action.EXECUTE);
            return MekanistTools.say(player, "Refilled " + (amount - left.getAmount()) + " mB.");
        }
        if (separator == null || !MekanistTools.owns(player, separator)) return false;
        var data = separator.getPersistentData();
        if (off.is(Items.LEVER)) {
            var tag = main.getTag();
            if (rank < 3 || tag == null || !tag.hasUUID(LINE) || !data.hasUUID(LINE) || !tag.getUUID(LINE).equals(data.getUUID(LINE)))
                return MekanistTools.say(player, "Dock at the Separator that filled this tank.");
            var outlet = tag.getBoolean(RIGHT) ? separator.rightTank : separator.leftTank;
            var offer = tank.extractChemical(outlet.getNeeded(), Action.SIMULATE);
            if (offer.isEmpty() || !offer.getType().getRegistryName().toString().equals(tag.getString(GAS))
                    || !outlet.insert(offer, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) return MekanistTools.say(player, "No room for this gas at that outlet.");
            outlet.insert(tank.extractChemical(offer.getAmount(), Action.EXECUTE), Action.EXECUTE, AutomationType.INTERNAL);
            return MekanistTools.say(player, "Returned " + offer.getAmount() + " mB.");
        }
        boolean right = off.is(Items.TORCH);
        var outlet = right ? separator.rightTank : separator.leftTank;
        if (outlet.isEmpty()) return MekanistTools.say(player, "This outlet is empty.");
        var gas = outlet.getType().getRegistryName();
        long moved = MekanistTools.drain(outlet, tank);
        if (moved == 0) return MekanistTools.say(player, "Use a matching tank with room for gas.");
        if (!data.hasUUID(LINE)) data.putUUID(LINE, UUID.randomUUID());
        separator.setChanged();
        var tag = main.getOrCreateTag();
        tag.putUUID(LINE, data.getUUID(LINE));
        tag.putBoolean(RIGHT, right);
        tag.putString(GAS, gas.toString());
        return MekanistTools.say(player, "Banked " + moved + " mB from the " + (right ? "right" : "left") + " outlet.");
    }
}
