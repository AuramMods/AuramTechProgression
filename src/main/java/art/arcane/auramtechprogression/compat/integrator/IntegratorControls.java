package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;
import org.cyclops.integrateddynamics.RegistryEntries;
import org.cyclops.integrateddynamics.api.evaluate.variable.ValueDeseralizationContext;
import org.cyclops.integrateddynamics.api.item.IVariableFacade;
import org.cyclops.integrateddynamics.blockentity.BlockEntityDryingBasin;
import org.cyclops.integrateddynamics.blockentity.BlockEntitySqueezer;
import org.cyclops.integrateddynamics.core.blockentity.BlockEntityMechanicalMachine;

final class IntegratorControls {
    static void tap(LeftClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isAlive() || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0)) return;
        var pos = event.getPos();
        var level = player.serverLevel();
        boolean amber = event.getItemStack().is(RegistryEntries.BLOCK_CRYSTALIZED_MENRIL_BLOCK.asItem());
        if ((!amber && !event.getItemStack().is(RegistryEntries.ITEM_WRENCH)) || !level.hasChunkAt(pos)) return;
        if (level.getBlockState(pos).is(RegistryEntries.BLOCK_CABLE)) {
            var perk = amber ? Perk.AMBER : Perk.SURVEY;
            int rank = rank(player, pos, perk);
            if (rank == 0) return;
            event.setCanceled(true);
            if (amber) AmberSnapshot.tap(player, pos, rank);
            else CircuitSurvey.inspect(player, pos, event.getFace(), rank);
            return;
        }
        if (amber) return;
        var station = level.getBlockEntity(pos);
        var held = player.getOffhandItem();
        if (station instanceof BlockEntitySqueezer press && (held.isEmpty() || held.is(Items.STICK))) {
            int rank = rank(player, pos, Perk.FOOT);
            if (rank == 0) return;
            event.setCanceled(true);
            FootSwitch.teach(player, press, rank, held.is(Items.STICK));
        } else if (station instanceof BlockEntityMechanicalMachine<?, ?> || station instanceof BlockEntityDryingBasin) {
            var card = offhand(player);
            if (station instanceof BlockEntityMechanicalMachine<?, ?> machine && (held.is(Items.COMPASS)
                    || card != null && card.isValid() && !(card instanceof PromiseCard))) {
                int rank = rank(player, pos, Perk.LENS);
                if (rank == 0) return;
                event.setCanceled(true);
                VariableLens.tap(player, machine, card, rank);
            } else if (held.is(Items.STICK) || held.is(Items.REDSTONE_TORCH) || card instanceof PromiseCard
                    || held.is(RegistryEntries.ITEM_VARIABLE) && !held.hasTag()) {
                int rank = rank(player, pos, Perk.PROMISE);
                if (rank == 0) return;
                event.setCanceled(true);
                BatchPromise.tap(player, station, card, rank);
            }
        }
    }

    static IVariableFacade offhand(ServerPlayer player) {
        var held = player.getOffhandItem();
        return held.is(RegistryEntries.ITEM_VARIABLE)
                ? RegistryEntries.ITEM_VARIABLE.getVariableFacade(ValueDeseralizationContext.of(player.level()), held) : null;
    }

    static int rank(ServerPlayer player, BlockPos pos, Perk perk) {
        int rank = IntegratorAdaptations.benefit(player, perk);
        return rank > 0 && player.blockPosition().closerThan(pos, 64) && IntegratorAdaptations.access(player, perk).test(pos) ? rank : 0;
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        AmberSnapshot.tick(player);
        if (player.tickCount % 5 == 0) {
            VariableLens.update(player);
            BatchPromise.checkJob(player);
        }
    }

    static void say(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
