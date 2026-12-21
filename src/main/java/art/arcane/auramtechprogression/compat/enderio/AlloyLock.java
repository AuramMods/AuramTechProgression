package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import com.enderio.enderio.api.conduits.connection.ConduitBlockConnection;
import com.enderio.enderio.content.machines.alloy.AlloySmelterBlockEntity;
import com.enderio.enderio.content.machines.alloy.AlloySmeltingRecipe;
import com.enderio.enderio.init.EIORecipes;
import com.enderio.enderio.integration.gamestages.StageRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

public final class AlloyLock {
    private record Delivery(WeakReference<BlockEntity> source, Direction from, Direction to, ItemStack after, int amount, long time) {}
    private static final Map<AlloySmelterBlockEntity, Map<Integer, Delivery>> deliveries = new WeakHashMap<>();
    private static final Map<AlloySmelterBlockEntity, ResourceLocation> orders = new WeakHashMap<>();

    private static boolean needs(AlloySmeltingRecipe recipe, ItemStack stack) {
        return recipe.inputs().stream().anyMatch(input -> input.ingredient().test(stack));
    }

    public static ItemStack insert(ServerLevel level, ConduitBlockConnection from, ConduitBlockConnection to,
                                   IItemHandler handler, ItemStack stack, boolean simulate, Operation<ItemStack> original) {
        if (simulate || level == null || !level.hasChunkAt(to.connectedBlockPos())
                || !(level.getBlockEntity(to.connectedBlockPos()) instanceof AlloySmelterBlockEntity smelter)) {
            return original.call(handler, stack, simulate);
        }
        var owner = EnderProgress.owner(smelter);
        int rank = owner == null ? 0 : EnderTools.rank(owner, smelter, Perk.ALLOY);
        if (rank < 3) orders.remove(smelter);
        var order = orders.get(smelter);
        if (order != null) {
            if (level.getRecipeManager().byKey(order).orElse(null) instanceof AlloySmeltingRecipe recipe
                    && StageRules.permitsRecipe(level, owner.getUUID(), recipe)) {
                if (!needs(recipe, stack)) return stack;
            } else orders.remove(smelter);
        }
        if (rank < 2 || !EnderAdaptations.access(owner, Perk.ALLOY, from.connectedBlockPos())) return original.call(handler, stack, false);
        var source = level.getBlockEntity(from.connectedBlockPos());
        var before = AlloySmelterBlockEntity.INPUTS.getItemStacks(smelter.getInventory()).stream().mapToInt(ItemStack::getCount).toArray();
        var remainder = original.call(handler, stack, false);
        var slots = AlloySmelterBlockEntity.INPUTS.getAccesses();
        for (int index = 0; index < slots.size(); index++) {
            var after = slots.get(index).getItemStack(smelter);
            int amount = after.getCount() - before[index];
            if (amount <= 0 || !ItemStack.isSameItemSameTags(stack, after)) continue;
            var log = deliveries.computeIfAbsent(smelter, ignored -> new HashMap<>());
            var previous = log.get(index);
            if (previous != null && previous.source.get() == source && previous.after.getCount() == before[index]
                    && ItemStack.isSameItemSameTags(previous.after, after) && previous.from == from.connectionSide()
                    && previous.to == to.connectionSide() && level.getGameTime() - previous.time < 1200) amount += previous.amount;
            log.put(index, new Delivery(new WeakReference<>(source), from.connectionSide(), to.connectionSide(),
                    after.copy(), amount, level.getGameTime()));
        }
        return remainder;
    }

    static boolean tap(ServerPlayer player, AlloySmelterBlockEntity smelter, ItemStack sample, ItemStack other) {
        int rank = EnderTools.rank(player, smelter, Perk.ALLOY);
        if (rank == 0) return false;
        var level = player.serverLevel();
        var recipe = level.getRecipeManager().getAllRecipesFor(EIORecipes.ALLOY_SMELTING.type().get()).stream()
                .filter(candidate -> !candidate.isSmelting() && ItemStack.isSameItemSameTags(candidate.output(), sample)
                        && StageRules.permitsRecipe(level, player.getUUID(), candidate)).findFirst().orElse(null);
        if (recipe == null) return false;
        if (rank == 3 && other.is(Items.HOPPER)) {
            if (recipe.id().equals(orders.get(smelter))) {
                orders.remove(smelter);
                EnderTools.say(player, "Accepting all inputs again.");
            } else {
                orders.put(smelter, recipe.id());
                EnderTools.say(player, "Accepting deliveries for " + sample.getHoverName().getString() + ".");
            }
            return true;
        }
        var slots = AlloySmelterBlockEntity.INPUTS.getAccesses();
        for (int index = 0; index < slots.size(); index++) {
            var slot = slots.get(index);
            var stack = slot.getItemStack(smelter);
            if (stack.isEmpty() || needs(recipe, stack)) continue;
            EnderTools.say(player, "Remove " + stack.getHoverName().getString() + " from input " + (index + 1) + ".");
            if (rank < 2 || !EnderTools.item(other, "conduit_probe")) return true;
            var log = deliveries.get(smelter);
            var delivery = log == null ? null : log.get(index);
            if (delivery != null && level.getGameTime() - delivery.time < 1200 && ItemStack.matches(delivery.after, stack)) {
                for (var route : BundleRoute.from(player, smelter, Perk.ALLOY)) {
                    var port = route.destination();
                    if (port.target() != delivery.source.get() || port.side() != delivery.from || route.source().side() != delivery.to
                            || !ConduitLens.config(port).canExtract(port.node()) || !ConduitLens.config(route.source()).isInsert()
                            || ConduitLens.config(port).extractChannel() != ConduitLens.config(route.source()).insertChannel()) continue;
                    var handler = port.handler(ForgeCapabilities.ITEM_HANDLER);
                    if (handler == null || !ItemHandlerHelper.insertItem(handler, stack.copyWithCount(delivery.amount), true).isEmpty()) continue;
                    var taken = stack.copyWithCount(delivery.amount);
                    log.remove(index);
                    slot.setStackInSlot(smelter, stack.copyWithCount(stack.getCount() - delivery.amount));
                    var rest = ItemHandlerHelper.insertItem(handler, taken, false);
                    if (!rest.isEmpty()) ItemHandlerHelper.giveItemToPlayer(player, rest);
                    EnderTools.say(player, "Returned " + (delivery.amount - rest.getCount()) + " to " + port.target().getBlockPos().toShortString());
                    return true;
                }
            }
            EnderTools.say(player, "No recent delivery with a clear way back.");
            return true;
        }
        EnderTools.say(player, "All supplied metals fit this alloy.");
        return true;
    }
}
