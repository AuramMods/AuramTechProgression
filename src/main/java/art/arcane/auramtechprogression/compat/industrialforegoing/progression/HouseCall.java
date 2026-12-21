package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import com.buuz135.industrial.api.transporter.TransporterTypeFactory.TransporterAction;
import com.buuz135.industrial.block.transportstorage.tile.TransporterTile;
import com.buuz135.industrial.block.transportstorage.transporter.TransporterItemType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraftforge.event.level.BlockEvent;

import java.util.HashMap;
import java.util.Map;

final class HouseCall {
    private static final Map<ServerPlayer, TransporterTile> links = new HashMap<>();
    private static final Map<ServerPlayer, ShulkerBoxBlockEntity> swaps = new HashMap<>();

    static boolean box(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock;
    }

    static boolean tap(ServerPlayer player, BlockPos pos) {
        int rank = FieldWorkshop.rank(player, Perk.FREIGHT, pos);
        if (rank == 0) return false;
        var hand = player.getMainHandItem();
        if (hand.is(Items.FEATHER) && player.level().getBlockEntity(pos) instanceof TransporterTile tile
                && IndustrialistProgress.owner(tile) == player) {
            links.put(player, tile);
            if (barrel(player) == null) return FieldWorkshop.say(player, "Add an Item Transporter output facing a barrel.");
            return FieldWorkshop.say(player, "Supply barrel linked. Use the first slot.");
        }
        if (!links.containsKey(player)) return false;
        var barrel = barrel(player);
        if (barrel == null) return FieldWorkshop.say(player, "Check your supply barrel and stay within 64 blocks.");
        if (box(hand) && rank >= 2 && barrel.getItem(0).isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            barrel.setItem(0, hand);
            return FieldWorkshop.say(player, "Box sent back.");
        }
        if (!hand.is(Items.FEATHER)) return false;
        if (!box(barrel.getItem(0)) || player.getInventory().getFreeSlot() < 0) return FieldWorkshop.say(player, "Check the box and leave one free slot.");
        player.getInventory().placeItemBackInInventory(barrel.removeItem(0, 1));
        return FieldWorkshop.say(player, "Box delivered.");
    }

    private static BarrelBlockEntity barrel(ServerPlayer player) {
        var tile = links.get(player);
        if (tile == null || tile.isRemoved() || player.level() != tile.getLevel() || IndustrialistProgress.owner(tile) != player
                || !IndustrialistAdaptations.access(player, Perk.FREIGHT, tile.getBlockPos()) || player.level().getBlockEntity(tile.getBlockPos()) != tile) return null;
        for (var side : tile.getTransporterTypeMap().entrySet()) {
            if (!(side.getValue() instanceof TransporterItemType items) || items.getAction() != TransporterAction.INSERT) continue;
            var pos = tile.getBlockPos().relative(side.getKey());
            if (IndustrialistAdaptations.access(player, Perk.FREIGHT, pos) && player.level().getBlockEntity(pos) instanceof BarrelBlockEntity barrel
                    && barrel.canOpen(player)) return barrel;
        }
        return null;
    }

    static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player && player.getOffhandItem().is(Items.FEATHER)
                && links.containsKey(player) && event.getLevel().getBlockEntity(event.getPos()) instanceof ShulkerBoxBlockEntity box)
            swaps.put(player, box);
    }

    static void tick(ServerPlayer player) {
        var box = swaps.remove(player);
        if (box == null || box.isRemoved() || box.getLevel() != player.level() || FieldWorkshop.rank(player, Perk.FREIGHT, box.getBlockPos()) < 3
                || player.level().getBlockEntity(box.getBlockPos()) != box || !box.canOpen(player) || !box.isEmpty()) return;
        var barrel = barrel(player);
        if (barrel == null || !box(barrel.getItem(0))) return;
        var stored = barrel.getItem(0);
        var data = BlockItem.getBlockEntityData(stored);
        if (data == null || data.contains("LootTable") || data.contains("Lock") || !data.contains("Items")) return;
        var cargo = NonNullList.withSize(box.getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(data, cargo);
        data.remove("Items");
        stored.addTagElement("BlockEntityTag", data);
        barrel.setChanged();
        for (int slot = 0; slot < cargo.size(); slot++) box.setItem(slot, cargo.get(slot));
        box.setChanged();
        FieldWorkshop.say(player, "Supplies unpacked. Empty box at home.");
    }

    static void clear(ServerPlayer player) {
        links.remove(player);
        swaps.remove(player);
    }
}
