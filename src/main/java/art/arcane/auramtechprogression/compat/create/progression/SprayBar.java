package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.fluids.spout.FillingBySpout;
import com.simibubi.create.content.fluids.spout.SpoutBlock;
import com.simibubi.create.content.fluids.spout.SpoutBlockEntity;
import com.simibubi.create.content.fluids.tank.storage.creative.CreativeFluidTankMountedStorage;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk.SPOUT;
import static art.arcane.auramtechprogression.compat.create.progression.Railhead.tell;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

public final class SprayBar {
    private static final String MOUNT = "auram.sprayBar";

    private SprayBar() {}

    static void use(ServerPlayer player, BlockEntity tile, int rank) {
        if (tile instanceof StationBlockEntity station) {
            if (rank >= 3) mount(player, station);
            else tell(player, "A train needs Spray Bar III.");
            return;
        }
        var spout = (SpoutBlockEntity) tile;
        var item = player.getMainHandItem().getItem();
        boolean water = item == Items.BLAZE_ROD;
        if (player.getCooldowns().isOnCooldown(Items.STICK) || player.getCooldowns().isOnCooldown(Items.BLAZE_ROD)) return;
        if (CreationistProgress.owner(spout) != player || spout.processingTicks != -1 || water && rank < 2) {
            tell(player, "Use your own idle Spout. Firefighting needs Spray Bar II.");
            return;
        }
        var tank = spout.getCapability(ForgeCapabilities.FLUID_HANDLER).orElse(null);
        if (tank == null) return;
        boolean used = water ? douse(player, spout.getBlockPos(), tank) : sweep(player, spout.getBlockPos(), tank);
        if (!used) {
            tell(player, water ? "Need 250 mB water and a fire on a moving contraption within 6 blocks."
                    : "Face a row of Depots with one fillable item each. Check the fluid.");
            return;
        }
        player.getCooldowns().addCooldown(item, 20);
        spout.sendSplash = true;
        spout.notifyUpdate();
    }

    private static boolean sweep(ServerPlayer player, BlockPos pos, IFluidHandler tank) {
        var level = player.serverLevel();
        int filled = 0;
        for (int index = 0; index < 8; index++) {
            var target = pos.below(2).relative(player.getDirection(), index);
            if (!Railhead.access(player, SPOUT, target, false) || !(level.getBlockEntity(target) instanceof DepotBlockEntity depot)) break;
            ItemStack input = depot.getHeldItem();
            if (input.getCount() != 1 || !FillingBySpout.canItemBeFilled(level, input)) continue;
            var fluid = tank.getFluidInTank(0).copy();
            int cost = FillingBySpout.getRequiredAmountForItem(level, input, fluid);
            if (cost <= 0 || cost > fluid.getAmount() || tank.drain(cost, SIMULATE).getAmount() != cost) continue;
            ItemStack result = FillingBySpout.fillItem(level, cost, input.copy(), fluid);
            if (result.isEmpty()) continue;
            var spent = tank.drain(cost, EXECUTE);
            if (spent.getAmount() != cost) {
                tank.fill(spent, EXECUTE);
                break;
            }
            depot.setHeldItem(result);
            depot.notifyUpdate();
            splash(level, target.above());
            filled++;
        }
        if (filled > 0) tell(player, "Filled " + filled + " items.");
        return filled > 0;
    }

    private static boolean douse(ServerPlayer player, BlockPos pos, IFluidHandler tank) {
        var level = player.serverLevel();
        var area = new AABB(pos).inflate(6);
        for (var ride : level.getEntitiesOfClass(AbstractContraptionEntity.class, area)) {
            if (!ride.isAlive() || ride.getContactPointMotion(Vec3.atCenterOf(pos)).lengthSqr() < 1e-6
                    || !Railhead.access(player, SPOUT, ride.blockPosition(), false)) continue;
            var covered = ride.getBoundingBox().inflate(1).intersect(area);
            var burning = level.getEntitiesOfClass(Entity.class, covered, Entity::isOnFire).stream()
                    .filter(entity -> Railhead.access(player, SPOUT, entity.blockPosition(), false)).limit(32).toList();
            var fires = BlockPos.betweenClosedStream(covered).filter(level::hasChunkAt)
                    .filter(target -> level.getBlockState(target).is(BlockTags.FIRE) && Railhead.access(player, SPOUT, target, true))
                    .map(BlockPos::immutable).limit(32).toList();
            if (burning.isEmpty() && fires.isEmpty()) continue;
            if (!water(tank, 250)) return false;
            burning.forEach(entity -> {
                entity.clearFire();
                splash(level, entity.blockPosition());
            });
            fires.forEach(target -> {
                level.removeBlock(target, false);
                splash(level, target);
            });
            return true;
        }
        return false;
    }

    private static boolean water(IFluidHandler tank, int cost) {
        var water = new FluidStack(Fluids.WATER, cost);
        if (tank.drain(water, SIMULATE).getAmount() != cost) return false;
        var spent = tank.drain(water, EXECUTE);
        if (spent.getAmount() == cost) return true;
        tank.fill(spent, EXECUTE);
        return false;
    }

    private static void splash(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleTypes.SPLASH, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 8, .3, .2, .3, .02);
    }

    private static void mount(ServerPlayer player, StationBlockEntity station) {
        var dock = station.getStation();
        Train train = dock == null ? null : dock.getPresentTrain();
        if (train == null || train.invalid || train.derailed || train.speed != 0 || !player.getUUID().equals(train.owner)) {
            tell(player, "Park your train at this stop first.");
            return;
        }
        var data = player.getPersistentData();
        var mount = data.getCompound(MOUNT);
        if (mount.hasUUID("Train") && train.id.equals(mount.getUUID("Train"))) {
            data.remove(MOUNT);
            tell(player, "Train watering off.");
            return;
        }
        for (int index = 0; index < train.carriages.size(); index++) {
            var entity = train.carriages.get(index).anyAvailableEntity();
            if (entity == null || entity.level() != player.level() || !Railhead.access(player, SPOUT, entity.blockPosition(), false)) continue;
            for (var block : entity.getContraption().getBlocks().values()) {
                if (!(block.state().getBlock() instanceof SpoutBlock)) continue;
                CompoundTag selected = new CompoundTag();
                selected.putUUID("Train", train.id);
                selected.putInt("Car", index);
                selected.putLong("Spout", block.pos().asLong());
                data.put(MOUNT, selected);
                tell(player, "Train watering on. Fill that car's tank and ride along.");
                return;
            }
        }
        tell(player, "Assemble a Spout and water tank on your train.");
    }

    public static void waterCrops(Train train, MinecraftServer server) {
        if (train.speed == 0 || train.invalid || train.derailed || server.getTickCount() % 2 != 0) return;
        var player = CreationistProgress.owner(server, train.owner);
        if (player == null || !player.getPersistentData().contains(MOUNT)) return;
        var mount = player.getPersistentData().getCompound(MOUNT);
        int index = mount.getInt("Car");
        if (!mount.hasUUID("Train") || !train.id.equals(mount.getUUID("Train")) || index < 0 || index >= train.carriages.size()
                || CreationistAdaptations.rank(player, SPOUT) < 3) return;
        var car = train.carriages.get(index);
        var entity = car.anyAvailableEntity();
        if (entity == null || !entity.isAlive() || entity.level() != player.level() || car.storage == null || car.presentInMultipleDimensions()
                || !Railhead.access(player, SPOUT, entity.blockPosition(), false)
                || train.carriages.stream().noneMatch(part -> part.anyAvailableEntity() != null && (part.anyAvailableEntity().hasPassenger(player)
                || part.anyAvailableEntity().getControllingPlayer().filter(train.owner::equals).isPresent()))) return;
        var block = entity.getContraption().getBlocks().get(BlockPos.of(mount.getLong("Spout")));
        if (block == null || !(block.state().getBlock() instanceof SpoutBlock)) return;
        BlockPos nozzle = BlockPos.containing(entity.toGlobalVector(Vec3.atCenterOf(block.pos()), 1));
        var level = player.serverLevel();
        var tank = car.storage.getFluids();
        if (!Railhead.access(player, SPOUT, nozzle, false) || tank.storages.values().stream().anyMatch(CreativeFluidTankMountedStorage.class::isInstance)) return;
        for (BlockPos soil : BlockPos.betweenClosed(nozzle.offset(-4, -4, -4), nozzle.offset(4, -1, 4))) {
            if (!level.hasChunkAt(soil)) continue;
            var state = level.getBlockState(soil);
            if (!(state.getBlock() instanceof FarmBlock) || state.getValue(FarmBlock.MOISTURE) >= 7 || !level.getBlockState(soil.above()).is(BlockTags.CROPS)
                    || !Railhead.access(player, SPOUT, soil, true)) continue;
            if (!water(tank, 25)) return;
            if (level.setBlockAndUpdate(soil, state.setValue(FarmBlock.MOISTURE, 7))) splash(level, soil.above());
            else tank.fill(new FluidStack(Fluids.WATER, 25), EXECUTE);
        }
    }
}
