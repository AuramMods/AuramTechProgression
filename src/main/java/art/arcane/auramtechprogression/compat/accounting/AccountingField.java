package art.arcane.auramtechprogression.compat.accounting;

import art.arcane.auramtechprogression.compat.field.FieldActions;
import com.tom.storagemod.item.WirelessTerminal;
import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import com.tom.storagemod.tile.InventoryConnectorBlockEntity;
import com.tom.storagemod.tile.LevelEmitterBlockEntity;
import com.tom.storagemod.tile.StorageTerminalBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.*;
import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.Perk.*;

final class AccountingField extends FieldActions {
    private static Function<ServerPlayer, AccountingField> sessions;
    private final List<ItemStack> supplies = new ArrayList<>();
    private BasicInventoryHopperBlockEntity drafting;
    final StockWatch watch = new StockWatch();
    final NetworkSurvey survey = new NetworkSurvey();
    PostingSlip.Receipt receipt;
    BasicInventoryHopperBlockEntity marked;
    StockOrder order;
    StockBand band;

    static void install() { sessions = install("accounting:field", AccountingField::new); }
    static AccountingField session(ServerPlayer player) { return sessions.apply(player); }

    static void link(ServerPlayer player, StorageTerminalBlockEntity terminal, boolean advanced) {
        session(player).watch.link(terminal, advanced);
    }

    @Override protected void tick(ServerPlayer player) {
        if (player.tickCount % 20 == 0) {
            survey.tick(player);
            watch.refresh(player);
        }
    }

    @Override protected Action action(ServerPlayer player) {
        var hand = player.getMainHandItem();
        var off = player.getOffhandItem();
        boolean sneak = player.isShiftKeyDown();
        if (hand.getItem() instanceof WirelessTerminal && rank(player, WATCH) > 0) {
            String label = !off.isEmpty() ? sneak ? "Unpin" : "Pin below " + off.getCount() : sneak ? "Refill list" : "Pull last pin";
            if (off.isEmpty() && rank(player, WATCH) < (sneak ? 3 : 2)) return new Action(watch.status() + "Hold a sample offhand", () -> watch.refresh(player));
            return new Action(watch.status() + label, () -> watch.use(player, off, sneak));
        }
        var hit = block(player, false);
        if (hit == null || !permitted(player, hit.getBlockPos(), false)) return null;
        var tile = player.level().getBlockEntity(hit.getBlockPos());
        if (tile instanceof BasicInventoryHopperBlockEntity hopper && AccountingProgress.operator(hopper) == player) {
            if (hand.is(Items.COMPASS) && (rank(player, SIGNAL) == 3 || rank(player, WATCH) == 3))
                return new Action("Mark refill hopper", () -> mark(player, hopper));
            if (off.is(Items.PAPER) && rank(player, CLERK) > 0) {
                if (!hand.isEmpty()) return new Action("List " + hand.getCount() + " " + hand.getHoverName().getString(), () -> add(player, hopper, hand));
                if (sneak && rank(player, CLERK) < 2) return null;
                return new Action(sneak ? "Pack missing items" : "Pack list", () -> pack(player, hopper, sneak));
            }
        }
        if (tile instanceof LevelEmitterBlockEntity emitter && rank(player, SIGNAL) >= (sneak ? 3 : 1))
            return new Action(hand.isEmpty() ? "Reset band" : (sneak ? "Refill to " : "High count: ") + hand.getCount(), () -> StockBand.set(player, emitter, hand, sneak));
        if (tile instanceof InventoryConnectorBlockEntity network && !hand.isEmpty() && rank(player, SURVEY) >= (sneak ? 3 : 1))
            return new Action(sneak ? "Move when connected" : "Survey stock", () -> survey.scan(player, network, hand, sneak));
        if (tile instanceof BaseContainerBlockEntity && hand.is(Items.COMPASS) && rank(player, SURVEY) == 3)
            return new Action("Mark survey destination", () -> survey.mark(player, tile));
        if (hand.is(Items.PAPER) && receipt != null) {
            if (tile == receipt.desk() && rank(player, POST) >= 2) return new Action("Undo deposit", () -> deliver(player, tile));
            if (tile instanceof BaseContainerBlockEntity && rank(player, POST) == 3)
                return new Action("Deliver " + receipt.stock().getCount() + " " + receipt.stock().getHoverName().getString(), () -> deliver(player, tile));
        }
        return null;
    }

    void deliver(ServerPlayer player, BlockEntity destination) {
        if (receipt == null || !receipt.deliver(player, destination)) { tell(player, "Check the posted stack, access and free space."); return; }
        receipt = null;
        tell(player, "Receipt settled.");
    }

    void mark(ServerPlayer player, BasicInventoryHopperBlockEntity hopper) {
        if (AccountingProgress.operator(hopper) != player || !Stockroom.allowed(player, hopper, SIGNAL, 3, true)
                && !Stockroom.allowed(player, hopper, WATCH, 3, true)) return;
        marked = hopper;
        tell(player, "Refill hopper: " + hopper.getBlockPos().toShortString());
    }

    void add(ServerPlayer player, BasicInventoryHopperBlockEntity hopper, ItemStack stack) {
        if (!Stockroom.allowed(player, hopper, CLERK, 1, true) || AccountingProgress.operator(hopper) != player || stack.isEmpty()) return;
        if (drafting != hopper) { supplies.clear(); drafting = hopper; }
        supplies.removeIf(entry -> ItemStack.isSameItemSameTags(entry, stack));
        if (supplies.size() >= 9) { tell(player, "This order already has nine items."); return; }
        supplies.add(stack.copy());
        tell(player, "Order: " + supplies.size() + " lines. Set " + stack.getHoverName().getString() + " to " + stack.getCount());
    }

    void pack(ServerPlayer player, BasicInventoryHopperBlockEntity hopper, boolean topUp) {
        if (drafting != hopper || !StockOrder.start(player, hopper, CLERK, topUp, supplies)) {
            tell(player, "Check the list, filter, output and your rank.");
            return;
        }
        supplies.clear();
    }
}
