package art.arcane.auramtechprogression.compat.networking;

import appeng.api.parts.IPartHost;
import appeng.api.storage.cells.IBasicCellItem;
import appeng.blockentity.crafting.CraftingBlockEntity;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.blockentity.storage.IOPortBlockEntity;
import appeng.core.definitions.AEItems;
import appeng.items.tools.powered.WirelessTerminalItem;
import appeng.parts.automation.ExportBusPart;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations.Perk;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;

final class NetworkingTools {
    static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    static void tap(LeftClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0)
                || !player.level().hasChunkAt(event.getPos())) return;
        var main = player.getMainHandItem();
        var pos = event.getPos();
        var target = player.level().getBlockEntity(pos);
        if (AEItems.METEORITE_COMPASS.isSameAs(main)) {
            if (use(event, player, Perk.CHARGE) > 0) ImpactSurvey.tap(player, pos);
        } else if (main.getItem() instanceof WirelessTerminalItem terminal) {
            int rank = use(event, player, Perk.REACH);
            if (rank > 0) WorkOrder.tap(player, terminal, pos, rank);
        } else if (main.getItem() instanceof IBasicCellItem && target instanceof IOPortBlockEntity) {
            int rank = use(event, player, Perk.MIGRATE);
            if (rank > 0) ColdStorage.hand(player, rank);
        } else if (AEItems.NETWORK_TOOL.isSameAs(main)) {
            if (target instanceof InscriberBlockEntity press) {
                int rank = use(event, player, Perk.INSCRIBE);
                if (rank > 0) PrintRun.tap(player, press, rank);
            } else if (target instanceof DriveBlockEntity drive) {
                if (use(event, player, Perk.MIGRATE) == 3) ColdStorage.drive(player, drive);
            } else if (target instanceof IPartHost host && host.getPart(event.getFace()) instanceof ExportBusPart bus) {
                int rank = use(event, player, Perk.BUS);
                if (rank > 0) PriorityFreight.tap(player, bus, rank);
            } else if (target instanceof CraftingBlockEntity cpu) {
                int rank = use(event, player, Perk.ASSEMBLE);
                if (rank > 0) CraftRescue.trace(player, cpu, rank);
            } else if (target instanceof PatternProviderBlockEntity provider && use(event, player, Perk.ASSEMBLE) == 3) {
                CraftRescue.route(player, provider);
            }
        }
    }

    private static int use(LeftClickBlock event, ServerPlayer player, Perk perk) {
        int rank = NetworkingAdaptations.benefit(player, perk);
        if (rank == 0 || !NetworkingAdaptations.access(player, perk, event.getPos())) return 0;
        event.setCanceled(true);
        return rank;
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 10 != 0) return;
        PrintRun.tick(player);
        CraftRescue.tick(player);
        PriorityFreight.tick(player);
        WorkOrder.tick(player);
    }
}
