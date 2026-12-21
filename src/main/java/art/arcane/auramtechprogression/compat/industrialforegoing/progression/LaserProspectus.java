package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import art.arcane.auramtechprogression.mixin.industrialforegoing.progression.LaserAccess;
import com.buuz135.industrial.block.resourceproduction.tile.OreLaserBaseTile;
import com.buuz135.industrial.item.LaserLensItem;
import com.buuz135.industrial.recipe.LaserDrillOreRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

final class LaserProspectus {
    private record Order(OreLaserBaseTile base, ItemStack spare, ItemStack target) {}
    private static final Map<ServerPlayer, Order> orders = new HashMap<>();

    static boolean tap(ServerPlayer player, BlockPos pos) {
        var lens = player.getMainHandItem();
        if (!(lens.getItem() instanceof LaserLensItem) || !(player.level().getBlockEntity(pos) instanceof OreLaserBaseTile base)) return false;
        int rank = FieldWorkshop.rank(player, Perk.LASER, pos);
        if (rank == 0) return false;
        var other = player.getOffhandItem();
        var access = (LaserAccess) base;
        var biome = player.level().getBiome(pos).unwrapKey().orElseThrow().location();
        var first = new TreeSet<String>();
        var second = new TreeSet<String>();
        boolean reachable = false;
        for (var recipe : player.level().getRecipeManager().getRecipes()) {
            if (!(recipe instanceof LaserDrillOreRecipe ore) || ore.getValidRarity(biome, access.auram$depth()) == null
                    || ore.output.getItems().length == 0) continue;
            if (ore.output.test(other)) reachable = true;
            var name = ore.output.getItems()[0].getHoverName().getString();
            if (ore.catalyst.test(lens)) first.add(name);
            if (ore.catalyst.test(other)) second.add(name);
        }
        FieldWorkshop.say(player, "Depth " + access.auram$depth() + " in " + biome.getPath().replace('_', ' ') + ". Main lens: " + ores(first));
        if (rank >= 2 && other.getItem() instanceof LaserLensItem) FieldWorkshop.say(player, "Other lens: " + ores(second));
        else if (rank >= 3 && !other.isEmpty() && IndustrialistProgress.owner(base) == player) {
            if (!reachable || first.isEmpty()) return FieldWorkshop.say(player, "Check that the ore and spare lens work here.");
            orders.put(player, new Order(base, lens.copyWithCount(1), other.copy()));
            FieldWorkshop.say(player, "Switch at " + other.getCount() + " " + other.getHoverName().getString() + " in the output.");
        }
        return true;
    }

    private static String ores(TreeSet<String> names) {
        return names.isEmpty() ? "no favored ores here" : String.join(", ", names);
    }

    static void tick(ServerPlayer player) {
        var order = orders.get(player);
        if (order == null) return;
        var base = order.base;
        if (base.isRemoved() || base.getLevel() != player.level() || FieldWorkshop.rank(player, Perk.LASER, base.getBlockPos()) < 3
                || IndustrialistProgress.owner(base) != player || player.level().getBlockEntity(base.getBlockPos()) != base) {
            clear(player);
            return;
        }
        var output = ((LaserAccess) base).auram$output();
        int count = 0;
        for (int slot = 0; slot < output.getSlots(); slot++) {
            var stack = output.getStackInSlot(slot);
            if (ItemStack.isSameItemSameTags(stack, order.target)) count += stack.getCount();
        }
        if (count < order.target.getCount()) return;
        var lenses = ((LaserAccess) base).auram$lenses();
        for (var spare : player.getInventory().items) {
            if (!ItemStack.isSameItemSameTags(spare, order.spare) || !lenses.isItemValid(0, order.spare)) continue;
            var old = lenses.getStackInSlot(0);
            if (!old.isEmpty() && spare.getCount() > 1 && player.getInventory().getFreeSlot() < 0) return;
            clear(player);
            lenses.setStackInSlot(0, spare.split(1));
            if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old);
            base.setChanged();
            FieldWorkshop.say(player, "Stock target met. First laser lens changed.");
            break;
        }
    }

    static void clear(ServerPlayer player) {
        orders.remove(player);
    }
}
