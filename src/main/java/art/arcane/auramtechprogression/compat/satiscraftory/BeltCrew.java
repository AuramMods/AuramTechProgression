package art.arcane.auramtechprogression.compat.satiscraftory;

import art.arcane.satiscraftory.block.ConveyorBlock;
import art.arcane.satiscraftory.block.entity.ConveyorBlockEntity;
import art.arcane.satiscraftory.block.entity.SplitterBlockEntity;
import art.arcane.satiscraftory.interaction.BeltTargeting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.List;

import static art.arcane.auramtechprogression.compat.satiscraftory.FactoryFloor.*;
import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.*;
import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.Perk.*;

public final class BeltCrew {
    private static final String CARGO = "auram.optimization.span";
    private static final List<String> DATA = List.of("buffer_slots", "inventory", "render_positions", "item_ids", "step_accumulator");
    private ConveyorBlockEntity ride;
    private double progress;
    private boolean crossing;
    private ItemStack parcel = ItemStack.EMPTY;
    private ConveyorBlockEntity bypass;
    private BlockPos shift;
    private long until;
    private ConveyorBlockEntity lifting;

    void use(ServerPlayer player, ConveyorBlockEntity belt) {
        if (belt.getEndPos() == null || belt.isRemoved() || !permitted(player, belt.getEndPos(), false)) return;
        var hand = player.getMainHandItem();
        if (hand.is(Items.FEATHER)) {
            if (!permits(player, SALVAGE, 1, belt.getBlockPos(), false) || player.isPassenger()) return;
            var route = belt.getRoute();
            double best = 2.25;
            for (int index = 0; index <= 128; index++) {
                double distance = route.position(index / 128.0).add(Vec3.atLowerCornerOf(belt.getBlockPos())).distanceToSqr(player.position());
                if (distance < best) {
                    best = distance;
                    progress = index / 128.0;
                    ride = belt;
                    crossing = false;
                }
            }
            tell(player, ride == belt ? "Riding. Sneak to stop." : "Stand beside the belt first.");
        } else if (hand.is(Items.LEAD)) {
            if (permits(player, SALVAGE, 3, belt.getBlockPos(), true)) transfer(player, belt);
        } else if (OptimizationProgress.owner(belt) == player && player.canReach(belt.getBlockPos(), 0)
                && permits(player, RELEASE, 1, belt.getBlockPos(), true) && permits(player, RELEASE, 1, belt.getEndPos(), true)) {
            var saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(CARGO);
            if (hand.is(Items.REPEATER)) {
                if (bypass == belt) { bypass = null; tell(player, "Bypass off."); return; }
                var offset = BlockPos.of(saved.getLong("Start")).subtract(belt.getBlockPos());
                if (saved.isEmpty() || rank(player, RELEASE) < 3 || offset.distManhattan(BlockPos.ZERO) != 1
                        || !BlockPos.of(saved.getLong("End")).equals(belt.getEndPos().offset(offset)) || !sameFaces(belt, saved)
                        || !saved.getString("Dimension").equals(player.level().dimension().location().toString())) {
                    tell(player, "Use a matching parallel belt one block from the lifted span."); return;
                }
                bypass = belt;
                shift = offset;
                until = player.level().getGameTime() + 1200;
                tell(player, "Bypass connected for one minute.");
            } else if (saved.isEmpty()) {
                if (belt.saveWithoutMetadata().getCompound("inventory").getList("Items", 10).isEmpty()) {
                    tell(player, "Wait for a load."); return;
                }
                lifting = belt;
                try { belt.destroyAt(player, Vec3.atCenterOf(belt.getBlockPos())); }
                finally { lifting = null; }
            } else restore(player, belt, saved);
        }
    }

    private static boolean sameFaces(ConveyorBlockEntity belt, CompoundTag saved) {
        return belt.getEndFacing().getName().equals(saved.getString("Output"))
                && belt.getBlockState().getValue(ConveyorBlock.FACING).getName().equals(saved.getString("Input"));
    }

    public static boolean capture(ConveyorBlockEntity belt) {
        var floor = active(belt);
        if (floor == null || floor.crew.lifting != belt) return false;
        var owner = OptimizationProgress.owner(belt);
        var persisted = owner.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.contains(CARGO)) return false;
        var saved = new CompoundTag();
        var state = belt.saveWithoutMetadata();
        for (String key : DATA) if (state.contains(key)) saved.put(key, state.get(key));
        saved.putLong("Start", belt.getBlockPos().asLong());
        saved.putLong("End", belt.getEndPos().asLong());
        saved.putString("Input", belt.getBlockState().getValue(ConveyorBlock.FACING).getName());
        saved.putString("Output", belt.getEndFacing().getName());
        saved.putString("Dimension", owner.level().dimension().location().toString());
        persisted.put(CARGO, saved);
        owner.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        tell(owner, "Cargo lifted. Rebuild an empty span and use shears to restore it.");
        return true;
    }

    private void restore(ServerPlayer player, ConveyorBlockEntity belt, CompoundTag saved) {
        boolean original = belt.getBlockPos().asLong() == saved.getLong("Start") && belt.getEndPos().asLong() == saved.getLong("End") && sameFaces(belt, saved);
        if (!saved.getString("Dimension").equals(player.level().dimension().location().toString()) || !original && rank(player, RELEASE) < 2) {
            tell(player, "Return to the original span."); return;
        }
        var state = belt.saveWithoutMetadata();
        if (!state.getCompound("inventory").getList("Items", 10).isEmpty() || state.getInt("buffer_slots") < saved.getInt("buffer_slots")) {
            tell(player, "Use an empty span at least as long as the old one."); return;
        }
        for (String key : DATA) if (saved.contains(key)) state.put(key, saved.get(key));
        belt.load(state);
        belt.setChanged();
        player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(CARGO);
        bypass = null;
        player.level().sendBlockUpdated(belt.getBlockPos(), belt.getBlockState(), belt.getBlockState(), 3);
        tell(player, "Cargo restored.");
    }

    public static BlockPos redirect(ConveyorBlockEntity belt, BlockPos normal) {
        var floor = active(belt);
        if (floor == null || floor.crew.bypass != belt) return normal;
        var crew = floor.crew;
        var owner = OptimizationProgress.owner(belt);
        var target = normal.offset(crew.shift);
        if (owner.level().getGameTime() >= crew.until || !permits(owner, RELEASE, 3, belt.getBlockPos(), true)
                || !permits(owner, RELEASE, 3, target, true)) {
            crew.bypass = null;
            return normal;
        }
        return target;
    }

    private void transfer(ServerPlayer player, ConveyorBlockEntity belt) {
        var inventory = player.getInventory();
        if (!parcel.isEmpty()) {
            int slot = inventory.findSlotMatchingItem(parcel);
            if (slot < 0) { parcel = ItemStack.EMPTY; tell(player, "Parcel no longer held."); return; }
            var port = belt.getCapability(ForgeCapabilities.ITEM_HANDLER, belt.getBlockState().getValue(ConveyorBlock.FACING).getOpposite()).resolve();
            if (port.isPresent() && ItemHandlerHelper.insertItem(port.get(), parcel.copy(), false).isEmpty()) {
                inventory.removeItem(slot, 1);
                parcel = ItemStack.EMPTY;
                tell(player, "Parcel posted.");
            }
            return;
        }
        if (ride != belt) { tell(player, "Board the belt first."); return; }
        var ray = BeltTargeting.playerRay(player, 1);
        var before = inventory.items.stream().mapToInt(ItemStack::getCount).toArray();
        for (long id : belt.saveWithoutMetadata().getLongArray("item_ids")) {
            if (id <= 0 || !belt.pickUpItem(player, id, ray)) continue;
            for (int slot = 0; slot < before.length; slot++) if (inventory.getItem(slot).getCount() > before[slot]) {
                parcel = inventory.getItem(slot).copyWithCount(1);
                tell(player, "Carrying " + parcel.getHoverName().getString() + ". Aim at another belt.");
                return;
            }
            return;
        }
        tell(player, "Aim at passing cargo and leave room in your inventory.");
    }

    void tick(ServerPlayer player) {
        if (ride == null) return;
        if (player.isShiftKeyDown() || player.isPassenger() || ride.isRemoved() || ride.getEndPos() == null
                || at(player, ride.getBlockPos()) != ride || !permits(player, SALVAGE, 1, ride.getBlockPos(), false)) { ride = null; return; }
        var route = ride.getRoute();
        double clearance = 0.42 / Math.max(1, route.length());
        progress = Math.min(1 - clearance, Math.max(clearance, progress + 0.18 / Math.max(1, route.length())));
        var destination = route.position(progress).add(Vec3.atLowerCornerOf(ride.getBlockPos())).add(route.lateral(progress).scale(0.48)).add(0, 0.15, 0);
        var move = destination.subtract(player.position());
        if (!permitted(player, BlockPos.containing(destination), false) || !clear(player, move)) { ride = null; return; }
        crossing = false;
        player.connection.teleport(destination.x, destination.y, destination.z, player.getYRot(), player.getXRot());
        player.fallDistance = 0;
        if (progress < 1 - clearance) return;
        var end = ride.getEndPos().relative(ride.getEndFacing());
        var next = at(player, end);
        if (next instanceof SplitterBlockEntity && rank(player, SALVAGE) >= 2) {
            Direction direction = player.getDirection();
            next = at(player, end.relative(direction));
            if (next instanceof ConveyorBlockEntity belt && belt.getBlockState().getValue(ConveyorBlock.FACING) != direction) next = null;
            crossing = true;
        }
        ride = next instanceof ConveyorBlockEntity belt ? belt : null;
        progress = 0;
    }

    private boolean clear(ServerPlayer player, Vec3 move) {
        var box = player.getBoundingBox();
        var level = player.level();
        if (!crossing) return move.lengthSqr() <= 4 && level.noCollision(player, box.expandTowards(move));
        return move.lengthSqr() <= 9 && level.noCollision(player, box.expandTowards(0, 1.1, 0))
                && level.noCollision(player, box.move(0, 1.1, 0).expandTowards(move))
                && level.noCollision(player, box.move(move).expandTowards(0, 1.1, 0));
    }
}
