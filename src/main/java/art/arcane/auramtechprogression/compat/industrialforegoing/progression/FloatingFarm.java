package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import com.buuz135.industrial.block.agriculturehusbandry.tile.HydroponicBedTile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class FloatingFarm {
    private record Feed(BlockEntity source, Direction face, List<HydroponicBedTile> row) {}
    private static final Map<ServerPlayer, Feed> feeds = new HashMap<>();
    private static final String TRAY = "AuramTray";

    static boolean tap(ServerPlayer player, BlockPos pos, Direction face) {
        var level = player.serverLevel();
        var hand = player.getMainHandItem();
        int rank = FieldWorkshop.rank(player, Perk.BEDS, pos);
        if (rank == 0 || hand.getTagElement(TRAY) != null) return false;
        var tile = level.getBlockEntity(pos);
        if (!(tile instanceof HydroponicBedTile bed)) {
            if (rank < 3 || tile == null || !tile.getCapability(ForgeCapabilities.FLUID_HANDLER, face).isPresent()) return false;
            feeds.put(player, new Feed(tile, face, new ArrayList<>()));
            return FieldWorkshop.say(player, "Tank linked. Use a tray on the side of a dock beside water.");
        }
        var top = pos.above();
        var crop = level.getBlockState(top);
        if (IndustrialistProgress.owner(bed) != player || !IndustrialistAdaptations.access(player, Perk.BEDS, top)
                || !(crop.getBlock() instanceof CropBlock) || level.getBlockEntity(top) != null || !bed.getWater().getFluid().getFluid().isSame(Fluids.WATER)
                || hand.getCount() != 1) return FieldWorkshop.say(player, "Use one bowl on your planted bed with water.");
        var mode = player.gameMode.getGameModeForPlayer();
        if (ForgeHooks.onBlockBreakEvent(level, mode, player, top) < 0 || ForgeHooks.onBlockBreakEvent(level, mode, player, pos) < 0
                || level.getBlockEntity(pos) != bed || level.getBlockState(top) != crop) return false;
        var tag = new CompoundTag();
        tag.putUUID("Tray", UUID.randomUUID());
        tag.putUUID("Grower", player.getUUID());
        tag.put("Bed", bed.saveWithoutMetadata());
        tag.put("State", NbtUtils.writeBlockState(bed.getBlockState()));
        tag.put("Crop", NbtUtils.writeBlockState(crop));
        level.removeBlockEntity(pos);
        level.setBlock(top, Blocks.AIR.defaultBlockState(), 18);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        hand.addTagElement(TRAY, tag);
        hand.setHoverName(Component.literal("Floating Farm tray"));
        return FieldWorkshop.say(player, "Packed your bed and crop.");
    }

    private static CompoundTag tray(ServerPlayer player, ItemStack stack) {
        var tag = stack.getTagElement(TRAY);
        return stack.is(Items.BOWL) && stack.getCount() == 1 && tag != null && tag.hasUUID("Grower") && tag.getUUID("Grower").equals(player.getUUID()) ? tag : null;
    }

    static void plant(RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getUseItem() == Event.Result.DENY || event.getUseBlock() == Event.Result.DENY
                || tray(player, event.getItemStack()) == null || event.getFace() == null || !player.canReach(event.getPos(), 0)) return;
        var pos = event.getPos().relative(event.getFace());
        int rank = FieldWorkshop.rank(player, Perk.BEDS, pos);
        if (rank == 0) return;
        var feed = feeds.get(player);
        boolean afloat = player.level().getBlockState(pos).is(Blocks.WATER);
        if (afloat && (rank < 3 || feed == null || !valid(player, feed.source)
                || !feed.source.getCapability(ForgeCapabilities.FLUID_HANDLER, feed.face).isPresent())) return;
        if (!unpack(player, event.getItemStack(), pos, afloat ? feed : null)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!afloat) return;
        for (var stack : player.getInventory().items) {
            if (feed.row.size() == 5) break;
            if (tray(player, stack) != null) {
                pos = pos.relative(player.getDirection().getClockWise());
                if (!unpack(player, stack, pos, feed)) break;
            }
        }
    }

    private static boolean unpack(ServerPlayer player, ItemStack stack, BlockPos pos, Feed feed) {
        var level = player.serverLevel();
        if (!IndustrialistAdaptations.access(player, Perk.BEDS, pos) || !IndustrialistAdaptations.access(player, Perk.BEDS, pos.above())
                || !level.isEmptyBlock(pos.above()) || (feed == null ? !level.isEmptyBlock(pos) : !level.getBlockState(pos).is(Blocks.WATER) || feed.row.size() >= 5)) return false;
        var tag = tray(player, stack);
        var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("State"));
        var crop = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("Crop"));
        var previous = level.getBlockState(pos);
        if (!(crop.getBlock() instanceof CropBlock) || !FieldWorkshop.place(player, Perk.BEDS, pos, state)) return false;
        if (!(level.getBlockEntity(pos) instanceof HydroponicBedTile bed) || !FieldWorkshop.place(player, Perk.BEDS, pos.above(), crop)) {
            level.setBlock(pos, previous, 3);
            return false;
        }
        bed.load(tag.getCompound("Bed").copy());
        bed.setChanged();
        stack.shrink(1);
        player.getInventory().placeItemBackInInventory(new ItemStack(Items.BOWL));
        if (feed != null) feed.row.add(bed);
        return true;
    }

    private static boolean valid(ServerPlayer player, BlockEntity tile) {
        return !tile.isRemoved() && tile.getLevel() == player.level() && IndustrialistAdaptations.access(player, Perk.BEDS, tile.getBlockPos())
                && player.level().getBlockEntity(tile.getBlockPos()) == tile;
    }

    static void tick(ServerPlayer player) {
        var feed = feeds.get(player);
        if (feed != null) {
            if (!valid(player, feed.source) || IndustrialistAdaptations.benefit(player, Perk.BEDS) < 3) clear(player);
            else feed.source.getCapability(ForgeCapabilities.FLUID_HANDLER, feed.face).ifPresent(source -> {
                feed.row.removeIf(bed -> !valid(player, bed) || IndustrialistProgress.owner(bed) != player);
                for (var bed : feed.row) {
                    int room = bed.getWater().fill(new FluidStack(Fluids.WATER, 100), FluidAction.SIMULATE);
                    if (room > 0) bed.getWater().fill(source.drain(new FluidStack(Fluids.WATER, room), FluidAction.EXECUTE), FluidAction.EXECUTE);
                }
            });
        }
        if (player.tickCount % 100 != 0 || IndustrialistAdaptations.benefit(player, Perk.BEDS) < 2) return;
        for (var vehicle : player.level().getEntitiesOfClass(Entity.class, player.getBoundingBox().inflate(8),
                entity -> (entity instanceof ChestBoat || entity instanceof MinecartChest) && player.distanceToSqr(entity) <= 64)) {
            if (vehicle.getDeltaMovement().lengthSqr() < 0.0001 || !IndustrialistAdaptations.access(player, Perk.BEDS, vehicle.blockPosition())) continue;
            if (((net.minecraft.world.entity.vehicle.ContainerEntity) vehicle).getLootTable() != null) continue;
            var cargo = (Container) vehicle;
            for (int slot = 0; slot < cargo.getContainerSize(); slot++) {
                var tag = tray(player, cargo.getItem(slot));
                if (tag == null) continue;
                var crop = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("Crop"));
                if (!(crop.getBlock() instanceof CropBlock plant) || plant.isMaxAge(crop)) continue;
                var bed = new HydroponicBedTile(vehicle.blockPosition(), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("State")));
                bed.load(tag.getCompound("Bed").copy());
                if (bed.getWater().getFluidAmount() < 10 || !bed.getWater().getFluid().getFluid().isSame(Fluids.WATER)
                        || bed.getEnergyStorage().extractEnergy(1000, true) != 1000) continue;
                bed.getWater().drainForced(10, FluidAction.EXECUTE);
                bed.getEnergyStorage().extractEnergy(1000, false);
                tag.put("Bed", bed.saveWithoutMetadata());
                tag.put("Crop", NbtUtils.writeBlockState(plant.getStateForAge(plant.getAge(crop) + 1)));
                cargo.setChanged();
            }
        }
    }

    static void clear(ServerPlayer player) {
        feeds.remove(player);
    }
}
