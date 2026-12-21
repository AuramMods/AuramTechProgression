package art.arcane.auramtechprogression.compat.create.progression;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.simibubi.create.Create;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packagePort.PackagePortBlockEntity;
import com.simibubi.create.content.logistics.packagePort.postbox.PostboxBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk.DISPATCH;
import static art.arcane.auramtechprogression.compat.create.progression.Railhead.tell;

final class ReturnAddress {
    private static final String STAMP = "auram.return";
    private static final String REPAIR = "auram.repair";

    private ReturnAddress() {}

    static boolean matches(Player player, BlockEntity tile) {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (tile instanceof PackagePortBlockEntity) {
            return main.is(Items.PAPER) && off.is(Items.STRING) || PackageItem.isPackage(main) && off.is(Items.PAPER);
        }
        return tile instanceof PackagerBlockEntity && (PackageItem.isPackage(main) && main.getTagElement(STAMP) != null
                || main.getTagElement(REPAIR) != null && off.is(Items.PAPER));
    }

    static void use(ServerPlayer player, BlockEntity tile, int rank) {
        if (!GameplaySkillXp.eligible(player) || !player.isAlive() || !player.mayBuild() || !Railhead.permitted(player, tile.getBlockPos(), false)) return;
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (tile instanceof PackagePortBlockEntity port) {
            if (rank < 1 || !Railhead.access(player, DISPATCH, tile.getBlockPos(), false)) return;
            String address = port.getFilterString();
            if (!specific(address) || PackageItem.isPackage(main) && (!empty(main) || PackageItem.hasFragmentData(main))) {
                tell(player, "Use an empty, loose Package and a port with one exact address.");
                return;
            }
            ItemStack parcel = main.is(Items.PAPER) ? PackageItem.containing(List.of()) : main.copyWithCount(1);
            var stamp = new CompoundTag();
            stamp.putUUID("Sender", player.getUUID());
            stamp.putString("Home", address);
            parcel.addTagElement(STAMP, stamp);
            parcel.setHoverName(Component.literal("Prepaid return to " + address));
            PackageItem.addAddress(parcel, address);
            off.shrink(1);
            main.shrink(1);
            if (main.isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND, parcel);
            else player.getInventory().placeItemBackInInventory(parcel);
            tell(player, "Prepaid for " + address + ". Sneak-use the box at a Packager with return goods offhand.");
            return;
        }
        if (main.getCount() != 1) return;
        var repair = main.getTagElement(REPAIR);
        if (repair != null) {
            if (main.isDamaged() || !main.isDamageableItem() || !repair.hasUUID("Sender")) {
                tell(player, "Fully repair the original first.");
                return;
            }
            var sender = CreationistProgress.owner(player.server, repair.getUUID("Sender"));
            String destination = nextStop(sender);
            if (destination == null) {
                tell(player, "Sender needs Return Address III and a train headed to a loaded, addressed Postbox.");
                return;
            }
            ItemStack original = main.copy();
            original.removeTagKey(REPAIR);
            off.shrink(1);
            seal(player, original, destination, "Repaired original");
            return;
        }
        CompoundTag stamp = main.getTagElement(STAMP);
        if (stamp == null || !stamp.hasUUID("Sender") || !specific(stamp.getString("Home")) || !empty(main)
                || off.isEmpty() || !off.getItem().canFitInsideContainerItems() || PackageItem.isPackage(off)) {
            tell(player, "Hold one stamped empty box and put the return goods in your offhand.");
            return;
        }
        ItemStack goods = off.copy();
        String address = stamp.getString("Home");
        String label = "Prepaid return";
        if (goods.isDamaged()) {
            if (rank < 2 || !player.getUUID().equals(stamp.getUUID("Sender")) || !Railhead.access(player, DISPATCH, tile.getBlockPos(), false)) {
                tell(player, "Request a replacement with your own stamp and Return Address II.");
                return;
            }
            var packager = (PackagerBlockEntity) tile;
            var pos = tile.getBlockPos();
            if (!player.level().hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) return;
            packager.updateSignAddress();
            if (!specific(packager.signBasedAddress) || address.equals(packager.signBasedAddress)) {
                tell(player, "Put the repair shop's address on a sign beside this Packager.");
                return;
            }
            label = "Replace " + goods.getHoverName().getString() + " for " + address;
            address = packager.signBasedAddress;
            goods.addTagElement(REPAIR, stamp.copy());
        }
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        seal(player, goods, address, label);
    }

    private static boolean specific(String address) {
        return address != null && !address.isBlank() && !address.contains("*") && !address.contains("?");
    }

    private static boolean empty(ItemStack parcel) {
        var items = PackageItem.getContents(parcel.copy());
        for (int slot = 0; slot < items.getSlots(); slot++) if (!items.getStackInSlot(slot).isEmpty()) return false;
        return true;
    }

    private static void seal(ServerPlayer player, ItemStack goods, String address, String label) {
        ItemStack parcel = PackageItem.containing(List.of(goods));
        PackageItem.addAddress(parcel, address);
        parcel.setHoverName(Component.literal(label));
        player.setItemInHand(InteractionHand.MAIN_HAND, parcel);
        tell(player, label + ". Ship to " + address + ".");
    }

    private static String nextStop(ServerPlayer sender) {
        if (CreationistAdaptations.rank(sender, DISPATCH) < 3) return null;
        String result = null;
        int checked = 0;
        for (var train : Create.RAILWAYS.trains.values()) {
            if (++checked > 256) break;
            var stop = train.navigation.destination;
            if (!sender.getUUID().equals(train.owner) || train.invalid || train.derailed || stop == null || stop.assembling
                    || stop.getBlockEntityDimension() != sender.level().dimension() || !Railhead.access(sender, DISPATCH, stop.getBlockEntityPos(), false)) continue;
            for (var pos : stop.connectedPorts.keySet()) {
                if (!Railhead.access(sender, DISPATCH, pos, false) || !(sender.level().getBlockEntity(pos) instanceof PostboxBlockEntity box)
                        || !specific(box.getFilterString())) continue;
                if (train.carriages.stream().anyMatch(car -> car.anyAvailableEntity() == sender.getVehicle() && sender.isPassenger())) return box.getFilterString();
                if (result != null) return null;
                result = box.getFilterString();
            }
        }
        return result;
    }
}
