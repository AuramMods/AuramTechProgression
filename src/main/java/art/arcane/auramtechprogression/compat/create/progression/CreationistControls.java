package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.content.fluids.spout.SpoutBlockEntity;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk;

final class CreationistControls {
    private CreationistControls() {}

    static boolean wrench(Player player) {
        return CreationistProgress.ICON.equals(BuiltInRegistries.ITEM.getKey(player.getOffhandItem().getItem()));
    }

    private static Perk control(Player actor, BlockEntity tile) {
        var item = actor.getMainHandItem();
        if (ReturnAddress.matches(actor, tile)) return Perk.DISPATCH;
        if (!wrench(actor)) return null;
        if (tile instanceof HandCrankBlockEntity && item.is(Items.CLOCK)) return Perk.MILL;
        if (tile.getBlockState().getBlock() instanceof ShaftBlock && (item.is(Items.CLOCK) || item.is(Items.LEVER) || item.is(Items.COMPASS))) return Perk.MILL;
        if (tile instanceof BasinBlockEntity && (item.is(Items.BOOK) || item.is(Items.PAPER) || item.is(Items.REDSTONE_TORCH))) return Perk.MIX;
        if (tile instanceof SpoutBlockEntity && (item.is(Items.STICK) || item.is(Items.BLAZE_ROD))) return Perk.SPOUT;
        if (tile instanceof StationBlockEntity) {
            if (item.is(Items.STICK)) return Perk.SPOUT;
            if (item.is(Items.RED_DYE) || item.is(Items.GREEN_DYE) || item.is(Items.COMPASS)) return Perk.TRAIN;
        }
        return null;
    }

    static void wind(PlayerInteractEvent.RightClickBlock event) {
        if (event.getItemStack().is(Items.CLOCK)) use(event, true);
    }

    static void use(PlayerInteractEvent.RightClickBlock event) {
        use(event, false);
    }

    private static void use(PlayerInteractEvent.RightClickBlock event, boolean winding) {
        Player actor = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !actor.isShiftKeyDown()
                || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || !event.getLevel().hasChunkAt(event.getPos()) || !actor.canReach(event.getPos(), 0)) return;
        BlockEntity tile = event.getLevel().getBlockEntity(event.getPos());
        if (tile == null || winding != (tile instanceof HandCrankBlockEntity)) return;
        Perk power = control(actor, tile);
        if (power == null) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!(actor instanceof ServerPlayer player)) return;
        int rank = CreationistAdaptations.rank(player, power);
        if (power == Perk.DISPATCH) {
            ReturnAddress.use(player, tile, rank);
            return;
        }
        if (rank == 0 || !Railhead.access(player, power, event.getPos(), false)) {
            Railhead.tell(player, power.name + " isn't available here.");
            return;
        }
        switch (power) {
            case MILL -> Kickstart.use(player, tile, rank);
            case MIX -> TestKitchen.use(player, (BasinBlockEntity) tile, rank);
            case SPOUT -> SprayBar.use(player, tile, rank);
            case TRAIN -> FlagStop.use(player, (StationBlockEntity) tile, rank);
            default -> throw new IllegalStateException(power.name);
        }
    }
}
