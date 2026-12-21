package art.arcane.auramtechprogression.compat.mekanism;

import art.arcane.auramtechprogression.compat.mekanism.MekanistAdaptations.Perk;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.security.ISecurityUtils;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.item.ItemConfigurator;
import mekanism.common.item.block.ItemBlockChemicalTank;
import mekanism.common.tier.ChemicalTankTier;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import mekanism.common.tile.machine.TileEntityElectrolyticSeparator;
import mekanism.common.tile.transmitter.TileEntityPressurizedTube;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;

final class MekanistTools {
    static boolean say(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
        return true;
    }

    static boolean tank(ServerPlayer player, ItemStack stack) {
        return stack.getCount() == 1 && stack.getItem() instanceof ItemBlockChemicalTank tank && tank.getTier() != ChemicalTankTier.CREATIVE
                && ISecurityUtils.INSTANCE.canAccess(player, stack);
    }

    static int rank(ServerPlayer player, Perk perk, BlockPos pos) {
        int rank = MekanistAdaptations.benefit(player, perk);
        return rank > 0 && MekanistAdaptations.access(player, perk, pos) ? rank : 0;
    }

    static boolean owns(ServerPlayer player, TileEntityMekanism tile) {
        return !tile.isRemoved() && player.level() == tile.getLevel() && MekanistProgress.owner(tile) == player
                && ISecurityUtils.INSTANCE.canAccess(player, tile);
    }

    static <Kind extends Chemical<Kind>, Stack extends ChemicalStack<Kind>> long drain(IChemicalTank<Kind, Stack> source,
                                                                                        IChemicalHandler<Kind, Stack> target) {
        if (source.isEmpty() || target == null) return 0;
        var offer = source.extract(source.getStored(), Action.SIMULATE, AutomationType.MANUAL);
        long amount = offer.getAmount() - target.insertChemical(offer, Action.SIMULATE).getAmount();
        if (amount == 0) return 0;
        var moved = source.extract(amount, Action.EXECUTE, AutomationType.MANUAL);
        var left = target.insertChemical(moved, Action.EXECUTE);
        if (!left.isEmpty()) source.insert(left, Action.EXECUTE, AutomationType.INTERNAL);
        return amount - left.getAmount();
    }

    static void tap(LeftClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0) || !player.level().hasChunkAt(event.getPos())) return;
        var main = player.getMainHandItem();
        var pos = event.getPos();
        var tile = player.level().getBlockEntity(pos);
        boolean handled = false;
        if (main.is(Items.STICK) || main.isEmpty() && tile instanceof TileEntityDigitalMiner) handled = MinerStencil.tap(player, pos);
        else if (main.getItem() instanceof ItemConfigurator && tile instanceof TileEntityPressurizedTube tube) handled = ChemicalLock.tap(player, tube);
        else if (tank(player, main)) {
            if (!main.getCapability(Capabilities.GAS_HANDLER).map(handler -> !handler.getChemicalInTank(0).isEmpty()).orElse(false)
                    && tile instanceof TileEntityMekanism machine && MekanistProgress.Machine.of(machine) == MekanistProgress.Machine.INFUSER)
                handled = InfusionTap.tap(player, machine);
            else handled = GasBank.tap(player, pos, tile instanceof TileEntityElectrolyticSeparator separator ? separator : null);
        } else if ((main.is(Items.PAPER) || main.is(Items.CLOCK)) && tile instanceof TileEntityMekanism machine)
            handled = OrePassport.tap(player, machine);
        if (handled) event.setCanceled(true);
    }

    static void clear(Player player) {
        MinerStencil.clear(player);
        InfusionTap.clear(player);
    }
}
