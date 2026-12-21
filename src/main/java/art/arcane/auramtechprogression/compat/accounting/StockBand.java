package art.arcane.auramtechprogression.compat.accounting;

import com.tom.storagemod.block.LevelEmitterBlock;
import com.tom.storagemod.tile.LevelEmitterBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.items.IItemHandler;

import java.util.List;

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.*;
import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.Perk.SIGNAL;
import static art.arcane.auramtechprogression.compat.accounting.Stockroom.*;
import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;

public final class StockBand {
    private final LevelEmitterBlockEntity emitter;
    private final ItemStack high;
    private final int low;
    private final boolean shortage;
    private final boolean automatic;
    private IItemHandler monitored;
    private boolean filling;
    private boolean cart;
    private long grace;

    private StockBand(LevelEmitterBlockEntity emitter, ItemStack stack, boolean automatic) {
        this.emitter = emitter;
        high = stack.copy();
        low = emitter.getCount();
        shortage = emitter.isLessThan();
        this.automatic = automatic;
    }

    static void set(ServerPlayer player, LevelEmitterBlockEntity emitter, ItemStack stack, boolean automatic) {
        var field = AccountingField.session(player);
        if (!allowed(player, emitter, SIGNAL, automatic ? 3 : 1, true) || AccountingProgress.operator(emitter) != player) return;
        if (stack.isEmpty()) {
            field.band = null;
            tell(player, "Emitter back to its normal threshold.");
            return;
        }
        if (!ItemStack.isSameItemSameTags(emitter.getFilter(), stack) || emitter.getCount() < 1 || stack.getCount() <= emitter.getCount()) {
            tell(player, "Hold the filtered item in a stack larger than the low count.");
            return;
        }
        var band = new StockBand(emitter, stack, automatic);
        if (automatic && !StockOrder.start(player, field.marked, SIGNAL, true, List.of(stack))) {
            tell(player, "Mark your filtered hopper feeding the monitored crate first.");
            return;
        }
        field.band = band;
        tell(player, "Stock band: below " + band.low + " to " + stack.getCount() + (automatic ? ", refill enabled." : "."));
    }

    private boolean active(ServerPlayer player) {
        return allowed(player, emitter, SIGNAL, 1, true) && emitter.getCount() == low && emitter.isLessThan() == shortage
                && AccountingProgress.operator(emitter) == player && ItemStack.isSameItemSameTags(emitter.getFilter(), high);
    }

    public static boolean managed(LevelEmitterBlockEntity emitter) {
        var player = AccountingProgress.operator(emitter);
        if (player == null) return false;
        var band = AccountingField.session(player).band;
        return band != null && band.emitter == emitter && band.active(player);
    }

    public static int threshold(LevelEmitterBlockEntity emitter, int normal, IItemHandler stock) {
        if (stock == null || !managed(emitter)) return normal;
        var player = AccountingProgress.operator(emitter);
        var band = AccountingField.session(player).band;
        boolean powered = emitter.getBlockState().getValue(LevelEmitterBlock.POWERED);
        boolean lowState = powered == band.shortage;
        boolean delayed = band.delay(player);
        if (band.automatic && stock.getSlots() <= 256 && permits(player, SIGNAL, 3, emitter.getBlockPos(), true)) {
            band.monitored = stock;
            int quantity = count(stock, band.high);
            if (quantity >= band.high.getCount()) band.filling = false;
            else if (!delayed && quantity < band.low && !band.filling) {
                band.filling = true;
                var field = AccountingField.session(player);
                if (field.order == null) StockOrder.start(player, field.marked, SIGNAL, true, List.of(band.high));
            }
        }
        int threshold = lowState ? band.high.getCount() : delayed ? 0 : band.low;
        return band.shortage ? threshold : threshold - 1;
    }

    private boolean delay(ServerPlayer player) {
        if (rank(player, SIGNAL) < 2) return false;
        var nearby = player.level().getEntitiesOfClass(AbstractMinecart.class, new AABB(emitter.getBlockPos()).inflate(4));
        long now = player.level().getGameTime();
        if (cart && nearby.isEmpty()) grace = now + 60;
        cart = !nearby.isEmpty();
        return now < grace;
    }

    boolean refill(ServerPlayer player, IItemHandler output) {
        return automatic && filling && output == monitored && active(player) && count(output, high) < high.getCount();
    }
}
