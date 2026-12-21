package art.arcane.auramtechprogression.compat.create.progression;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import com.mojang.logging.LogUtils;
import com.simibubi.create.Create;
import com.simibubi.create.content.equipment.armor.BacktankUtil;
import com.simibubi.create.content.fluids.spout.FillingBySpout;
import com.simibubi.create.content.fluids.spout.SpoutBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.behaviour.BeltProcessingBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.crank.HandCrankBlock;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.logistics.packagePort.postbox.PostboxBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.station.GlobalPackagePort;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fluids.FluidStack;

import java.util.List;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk;
import static art.arcane.auramtechprogression.compat.create.progression.RailheadIntegration.block;
import static art.arcane.auramtechprogression.compat.create.progression.RailheadIntegration.check;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

final class CreationistIntegration {
    private static final BlockPos WORKSHOP = new BlockPos(4, 110, 6);
    private static final Id SKILL = Id.parse("auram:creationist");
    private final ServerPlayer owner;
    private final ServerPlayer neighbor;
    private final ServerLevel level;
    private final Train train;
    private final CarriageContraptionEntity carriage;
    private final GlobalStation dock;

    CreationistIntegration(ServerPlayer owner, ServerPlayer neighbor, Train train, CarriageContraptionEntity carriage, GlobalStation dock) {
        this.owner = owner;
        this.neighbor = neighbor;
        level = owner.serverLevel();
        this.train = train;
        this.carriage = carriage;
        this.dock = dock;
    }

    void run() {
        TechPlaytest.unbindCompass(owner);
        for (var perk : Perk.values()) {
            if (perk == Perk.PRINT) continue;
            var result = TechPlaytest.locked(owner, SKILL, perk.id);
            check(result.status() == LearnResult.Status.CANCELLED, perk.name + " locked until proof");
        }
        var ride = new MovingSeat();
        level.addFreshEntity(ride);
        var failures = new AssertionError("Incomplete scenarios");
        for (var scenario : List.<Runnable>of(this::kickstart, this::kitchen, () -> spray(ride), () -> brake(ride), this::returns, this::signals)) {
            try {
                scenario.run();
            } catch (RuntimeException | AssertionError failure) {
                LogUtils.getLogger().error("Scenario failed", failure);
                failures.addSuppressed(failure);
            }
        }
        ride.discard();
        if (failures.getSuppressed().length > 0) throw failures;
    }

    private void buy(Perk perk, int rank) {
        var profile = AuramAdapt.profile(owner);
        if (rank == 1) check(CreationistProgress.has(owner, perk.proof) && !CreationistProgress.has(neighbor, perk.proof), perk.name + " personal proof");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && CreationistAdaptations.rank(owner, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3) && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0),
                perk.name + " purchase " + rank + ": " + result.status());
    }

    private void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(owner, perk.id, () -> buy(perk, 1), () -> CreationistAdaptations.rank(owner, perk), stock);
    }

    private BlockEntity install(BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state);
        var tile = level.getBlockEntity(pos);
        tile.getPersistentData().putUUID("auram.creationist.owner", owner.getUUID());
        return tile;
    }

    private ItemStack wrench() {
        return new ItemStack(BuiltInRegistries.ITEM.get(CreationistProgress.ICON));
    }

    private void use(BlockPos pos, Item item) {
        use(owner, pos, new ItemStack(item), wrench());
    }

    private void use(ServerPlayer actor, BlockPos pos, ItemStack main, ItemStack off) {
        actor.setPos(Vec3.atCenterOf(pos.north(2)));
        actor.setItemInHand(InteractionHand.MAIN_HAND, main);
        actor.setItemInHand(InteractionHand.OFF_HAND, off);
        if (!TechPlaytest.sneakUse(actor, pos, Direction.UP)) throw new AssertionError("No control: " + main + " on " + pos);
    }

    private void advance(int ticks) {
        level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + ticks);
    }

    private void turn(HandCrankBlockEntity crank, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            advance(1);
            owner.getCooldowns().tick();
            ((KineticBlockEntity) level.getBlockEntity(crank.getBlockPos().west())).tick();
            crank.tick();
            Kickstart.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, owner));
        }
    }

    private void wind(HandCrankBlockEntity crank) {
        for (int count = 0; count < 4; count++) {
            use(crank.getBlockPos(), Items.CLOCK);
            check(owner.getPersistentData().getInt("auram.kickstart.turns") == count + 1,
                    "wind " + (count + 1) + " at " + CreationistProgress.blockPath(crank) + ": speed " + crank.getSpeed()
                            + ", source " + crank.hasSource() + ", use " + crank.inUse + ", food " + owner.getFoodData().getFoodLevel()
                            + ", owned " + (CreationistProgress.owner(crank) == owner) + ", cooldown " + owner.getCooldowns().isOnCooldown(Items.CLOCK)
                            + ", access " + Railhead.access(owner, Perk.MILL, crank.getBlockPos(), false));
            turn(crank, 10);
        }
    }

    private void kickstart() {
        var mill = (MillstoneBlockEntity) install(WORKSHOP, block("millstone").defaultBlockState());
        mill.inputInv.setStackInSlot(0, new ItemStack(Items.WHEAT));
        for (int tick = 0; tick < 200 && !mill.inputInv.getStackInSlot(0).isEmpty(); tick++) {
            mill.setSpeed(64);
            mill.tick();
        }
        check(!mill.outputInv.getStackInSlot(0).isEmpty(), "milled stock");
        var pos = WORKSHOP.south(3);
        var state = block("shaft").defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X);
        var shaft = (KineticBlockEntity) install(pos, state);
        var crank = (HandCrankBlockEntity) install(pos.east(), block("hand_crank").defaultBlockState().setValue(HandCrankBlock.FACING, Direction.EAST));
        unlock(Perk.MILL, () -> {
            use(crank.getBlockPos(), Items.CLOCK);
            return crank.inUse == 0 && owner.getPersistentData().getInt("auram.kickstart.turns") == 0;
        });
        wind(crank);
        use(pos, Items.LEVER);
        check(shaft.getSpeed() == 0, "no reverse at I");
        use(pos, Items.CLOCK);
        check(shaft.getSpeed() > 0, "paid start: turns " + owner.getPersistentData().getInt("auram.kickstart.turns")
                + ", crank " + crank.getSpeed() + ", shaft " + shaft.getSpeed() + ", removed " + shaft.isRemoved());
        turn(crank, 39);
        check(shaft.getSpeed() > 0, "forward still turning at 39 ticks: crank " + crank.inUse + ", source " + crank.hasSource());
        turn(crank, 1);
        use(pos, Items.CLOCK);
        check(shaft.getSpeed() == 0, "spent charge cannot restart");
        buy(Perk.MILL, 2);
        wind(crank);
        use(pos, Items.LEVER);
        turn(crank, 20);
        check(shaft.getSpeed() < 0, "reverse drive");
        turn(crank, 20);
        buy(Perk.MILL, 3);
        var source = (KineticBlockEntity) install(pos.south(3), state);
        source.setSpeed(-32);
        wind(crank);
        use(source.getBlockPos(), Items.COMPASS);
        use(pos, Items.COMPASS);
        turn(crank, 99);
        check(source.getSpeed() == -32 && shaft.getSpeed() == source.getSpeed(), "coupled reverse handoff");
        turn(crank, 1);
        check(source.getSpeed() == -32 && shaft.getSpeed() == 0, "timed handoff released");
    }

    private BasinBlockEntity basin(BlockPos pos, Item dye) {
        var basin = (BasinBlockEntity) install(pos, block("basin").defaultBlockState());
        install(pos.above(2), block("mechanical_mixer").defaultBlockState());
        basin.inputInventory.setStackInSlot(0, new ItemStack(Items.RED_DYE));
        basin.inputInventory.setStackInSlot(1, new ItemStack(dye));
        return basin;
    }

    private void mix(BasinBlockEntity basin) {
        var mixer = (MechanicalMixerBlockEntity) level.getBlockEntity(basin.getBlockPos().above(2));
        mixer.basinChecker.scheduleUpdate();
        for (int tick = 0; tick < 150; tick++) {
            mixer.setSpeed(64);
            mixer.tick();
        }
    }

    private void kitchen() {
        mix(basin(WORKSHOP.east(3), Items.YELLOW_DYE));
        var first = basin(WORKSHOP.east(5), Items.YELLOW_DYE);
        var second = basin(WORKSHOP.east(7), Items.BLUE_DYE);
        unlock(Perk.MIX, () -> {
            use(first.getBlockPos(), Items.BOOK);
            return !RailheadIntegration.preview && first.getOutputInventory().isEmpty();
        });
        use(first.getBlockPos(), Items.BOOK);
        var mixer = (TestKitchen.Mixer) level.getBlockEntity(first.getBlockPos().above(2));
        check(RailheadIntegration.preview && mixer.auram$nextRecipe().getResultItem(level.registryAccess()).is(Items.ORANGE_DYE)
                && first.inputInventory.getStackInSlot(0).getCount() == 1 && first.getOutputInventory().isEmpty(), "read-only batch preview");
        buy(Perk.MIX, 2);
        use(first.getBlockPos(), Items.PAPER);
        use(second.getBlockPos(), Items.PAPER);
        var wrong = new ItemStack(Items.BLUE_DYE);
        check(first.inputInventory.insertItem(2, wrong, true) == wrong && first.inputInventory.insertItem(2, wrong, false) == wrong
                && first.inputInventory.getStackInSlot(2).isEmpty(), "simulated and real wrong input returned");
        buy(Perk.MIX, 3);
        use(first.getBlockPos(), Items.REDSTONE_TORCH);
        use(second.getBlockPos(), Items.REDSTONE_TORCH);
        mix(second);
        check(second.getOutputInventory().isEmpty() && !second.inputInventory.isEmpty(), "second mixer waits without spending");
        mix(first);
        check(first.getOutputInventory().getStackInSlot(0).is(Items.ORANGE_DYE), "first locked output");
        mix(second);
        check(second.getOutputInventory().getStackInSlot(0).is(Items.PURPLE_DYE), "second locked output");
        use(first.getBlockPos(), Items.PAPER);
        check(first.inputInventory.insertItem(0, wrong, false).isEmpty(), "manual unlock accepts other inputs");
    }

    private final class MovingSeat extends CarriageContraptionEntity {
        MovingSeat() {
            super(carriage.getType(), CreationistIntegration.this.level);
            trainId = train.id;
            var machine = new CarriageContraption(Direction.EAST);
            machine.anchor = WORKSHOP.above(5);
            machine.bounds = new AABB(BlockPos.ZERO);
            machine.getSeats().add(BlockPos.ZERO);
            setContraption(machine);
            setInitialOrientation(Direction.SOUTH);
            startAtInitialYaw();
            setPos(Vec3.atCenterOf(machine.anchor));
            setBoundingBox(new AABB(machine.anchor));
            prevPosInvalid = false;
            xo = getX() - .25;
            yo = getY();
            zo = getZ();
        }
    }

    private void spray(MovingSeat ride) {
        var pos = WORKSHOP.above(5).east(3);
        var spout = (SpoutBlockEntity) install(pos, block("spout").defaultBlockState());
        var depot = (DepotBlockEntity) install(pos.below(2), block("depot").defaultBlockState());
        var next = (DepotBlockEntity) install(pos.below(2).south(), block("depot").defaultBlockState());
        var tank = spout.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(AssertionError::new);
        tank.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        spout.processingTicks = 5;
        depot.setHeldItem(new ItemStack(Items.BUCKET));
        spout.getBehaviour(BeltProcessingBehaviour.TYPE).handleHeldItem(new TransportedItemStack(new ItemStack(Items.BUCKET)),
                depot.getBehaviour(TransportedItemStackHandlerBehaviour.TYPE));
        check(tank.getFluidInTank(0).isEmpty(), "Spout spends full bucket");
        spout.processingTicks = -1;
        tank.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        depot.setHeldItem(new ItemStack(Items.GLASS_BOTTLE));
        next.setHeldItem(new ItemStack(Items.GLASS_BOTTLE));
        int cost = FillingBySpout.getRequiredAmountForItem(level, depot.getHeldItem(), tank.getFluidInTank(0).copy());
        owner.setYRot(0);
        unlock(Perk.SPOUT, () -> {
            use(pos, Items.STICK);
            return tank.getFluidInTank(0).getAmount() == 1000 && depot.getHeldItem().is(Items.GLASS_BOTTLE);
        });
        use(pos, Items.STICK);
        int left = tank.getFluidInTank(0).getAmount();
        check(depot.getHeldItem().is(Items.POTION) && next.getHeldItem().is(Items.POTION) && left == 1000 - 2 * cost,
                "two normal fills: cost " + cost + ", left " + left);
        buy(Perk.SPOUT, 2);
        var fire = ride.blockPosition().east();
        level.setBlockAndUpdate(fire.below(), Blocks.NETHERRACK.defaultBlockState());
        level.setBlockAndUpdate(fire, Blocks.FIRE.defaultBlockState());
        use(pos, Items.BLAZE_ROD);
        check(level.getBlockState(fire).is(Blocks.FIRE), "sweep cooldown blocks spray");
        owner.getCooldowns().removeCooldown(Items.STICK);
        use(pos, Items.BLAZE_ROD);
        check(level.isEmptyBlock(fire) && tank.getFluidInTank(0).getAmount() == left - 250, "moving fire doused for 250 mB");
        buy(Perk.SPOUT, 3);
        var mobile = train.carriages.get(0).storage.getFluids();
        check(mobile.fill(new FluidStack(Fluids.WATER, 100), EXECUTE) == 100, "mounted water tank filled");
        var soil = carriage.blockPosition().below(2).south();
        level.setBlockAndUpdate(soil, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(soil.above(), Blocks.WHEAT.defaultBlockState());
        use(dock.getBlockEntityPos(), Items.STICK);
        train.speed = .2;
        SprayBar.waterCrops(train, level.getServer());
        check(mobile.getFluidInTank(0).getAmount() == 100, "no absent rider watering");
        carriage.setControllingPlayer(owner.getUUID());
        SprayBar.waterCrops(train, level.getServer());
        SprayBar.waterCrops(train, level.getServer());
        check(level.getBlockState(soil).getValue(FarmBlock.MOISTURE) == 7 && mobile.getFluidInTank(0).getAmount() == 75, "water dry crops once");
        train.speed = 0;
        carriage.setControllingPlayer(null);
        use(dock.getBlockEntityPos(), Items.STICK);
    }

    private void jet() {
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(owner, InteractionHand.MAIN_HAND));
    }

    private void brake(MovingSeat ride) {
        var tank = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:copper_backtank")));
        tank.getOrCreateTag().putFloat("Air", 100);
        owner.setItemSlot(EquipmentSlot.CHEST, tank);
        owner.setItemInHand(InteractionHand.OFF_HAND, wrench());
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FEATHER));
        BacktankUtil.consumeAir(owner, tank, 1);
        owner.setOnGround(false);
        owner.fallDistance = 12;
        owner.setDeltaMovement(1, -1, 0);
        unlock(Perk.AIR, () -> {
            jet();
            return owner.fallDistance == 12 && owner.getDeltaMovement().y == -1 && BacktankUtil.getAir(tank) == 99;
        });
        jet();
        check(owner.fallDistance == 0 && owner.getDeltaMovement().equals(Vec3.ZERO) && BacktankUtil.getAir(tank) == 89, "fall arrested for ten air");
        buy(Perk.AIR, 2);
        var center = ride.toGlobalVector(Vec3.atCenterOf(BlockPos.ZERO), 1);
        owner.setPos(center.add(0, -owner.getEyeHeight(), -3));
        owner.setXRot(0);
        owner.setYRot(0);
        jet();
        check(!owner.isPassenger() && BacktankUtil.getAir(tank) == 89, "brake cooldown");
        owner.getCooldowns().removeCooldown(Items.FEATHER);
        jet();
        check(owner.getVehicle() == ride && BacktankUtil.getAir(tank) == 79, "moving seat caught");
        buy(Perk.AIR, 3);
        owner.getCooldowns().removeCooldown(Items.FEATHER);
        jet();
        var velocity = owner.getDeltaMovement();
        check(!owner.isPassenger() && velocity.y > .5 && velocity.z > .5 && velocity.x > .2 && BacktankUtil.getAir(tank) == 69,
                "jump inherits motion: " + velocity);
    }

    private void returns() {
        var pos = WORKSHOP.east(8).south(4);
        var barrel = (BarrelBlockEntity) install(pos.north(), Blocks.BARREL.defaultBlockState());
        barrel.setItem(0, new ItemStack(Items.STONE));
        var packager = (PackagerBlockEntity) install(pos, block("packager").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
        packager.targetInventory.findNewCapability();
        packager.activate();
        check(packager.buttonCooldown == 40 && barrel.isEmpty() && PackageItem.isPackage(packager.heldBox), "packager spends stock with stock cooldown");
        var home = (PostboxBlockEntity) install(pos.south(2), block("red_postbox").defaultBlockState());
        home.addressFilter = "Home";
        unlock(Perk.DISPATCH, () -> {
            use(owner, home.getBlockPos(), PackageItem.containing(List.of()), new ItemStack(Items.PAPER));
            return owner.getOffhandItem().is(Items.PAPER) && !"Home".equals(PackageItem.getAddress(owner.getMainHandItem()));
        });
        use(owner, home.getBlockPos(), PackageItem.containing(List.of()), new ItemStack(Items.PAPER));
        check(owner.getOffhandItem().isEmpty() && PackageItem.getAddress(owner.getMainHandItem()).equals("Home"), "stamp paid");
        use(neighbor, pos, owner.getMainHandItem().split(1), new ItemStack(Items.DIAMOND, 3));
        var returned = neighbor.getMainHandItem();
        check(neighbor.getOffhandItem().isEmpty() && PackageItem.getAddress(returned).equals("Home")
                && PackageItem.getContents(returned).getStackInSlot(0).getCount() == 3, "untrained helper seals return");
        buy(Perk.DISPATCH, 2);
        use(owner, home.getBlockPos(), new ItemStack(Items.PAPER), new ItemStack(Items.STRING));
        var tool = new ItemStack(Items.IRON_PICKAXE);
        tool.setDamageValue(55);
        use(owner, pos, owner.getMainHandItem(), tool);
        check(owner.getOffhandItem() == tool, "missing repair shop does not consume tool");
        level.setBlockAndUpdate(pos.west().below(), Blocks.STONE.defaultBlockState());
        var sign = (SignBlockEntity) install(pos.west(), Blocks.OAK_SIGN.defaultBlockState());
        sign.setText(new SignText().setMessage(0, Component.literal("Workshop")), true);
        use(owner, pos, owner.getMainHandItem(), tool);
        var request = owner.getMainHandItem();
        var original = PackageItem.getContents(request).getStackInSlot(0);
        check(owner.getOffhandItem().isEmpty() && PackageItem.getAddress(request).equals("Workshop")
                && request.getHoverName().getString().contains("Home") && original.getDamageValue() == 55, "damaged original in repair request");
        buy(Perk.DISPATCH, 3);
        owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        original.setDamageValue(0);
        use(neighbor, pos, original, new ItemStack(Items.PAPER));
        check(neighbor.getMainHandItem() == original && !neighbor.getOffhandItem().isEmpty(), "no route preserves original and paper");
        var mailbox = (PostboxBlockEntity) install(dock.getBlockEntityPos().east(), block("blue_postbox").defaultBlockState());
        mailbox.addressFilter = "Platform";
        var port = new GlobalPackagePort();
        port.address = mailbox.addressFilter;
        dock.connectedPorts.put(mailbox.getBlockPos(), port);
        train.leaveStation();
        train.navigation.startNavigation(train.navigation.findPathTo(dock, 256));
        use(neighbor, pos, original, neighbor.getOffhandItem());
        var parcel = neighbor.getMainHandItem();
        check(PackageItem.getAddress(parcel).equals("Platform") && neighbor.getOffhandItem().isEmpty()
                && PackageItem.getContents(parcel).getStackInSlot(0).is(Items.IRON_PICKAXE), "helper returns original to sender's next station");
        dock.connectedPorts.clear();
        train.navigation.cancelNavigation();
    }

    private void signals() {
        var car = train.carriages.get(0);
        var stock = car.storage.getMountedItems();
        stock.setStackInSlot(0, new ItemStack(Items.COAL));
        train.burnFuel();
        check(train.fuelTicks == 1600 && stock.getStackInSlot(0).isEmpty(), "train consumes real coal at normal value");
        var front = car.getLeadingPoint();
        var end = RailheadIntegration.station(level, train.graph, front.node1, front.node2, dock.getBlockEntityPos().east(4), 22);
        end.name = "Terminus";
        var schedule = new Schedule();
        var entry = new ScheduleEntry();
        entry.instruction = new DestinationInstruction();
        entry.instruction.getData().putString("Text", end.name);
        schedule.entries.add(entry);
        train.leaveStation();
        train.runtime.setSchedule(schedule, false);
        train.tick(level);
        check(train.navigation.destination == end && train.runtime.state == ScheduleRuntime.State.IN_TRANSIT, "scheduled terminus");
        train.speed = .1;
        use(neighbor, dock.getBlockEntityPos(), new ItemStack(Items.RED_DYE), wrench());
        check(train.navigation.destination == end, "neighbor cannot redirect train");
        unlock(Perk.TRAIN, () -> {
            use(dock.getBlockEntityPos(), Items.RED_DYE);
            return train.navigation.destination == end && !FlagStop.active(train);
        });
        use(dock.getBlockEntityPos(), Items.RED_DYE);
        check(train.navigation.destination == dock && FlagStop.active(train), "approaching train flagged");
        arrive(dock);
        train.tick(level);
        advance(199);
        train.tick(level);
        check(train.getCurrentStation() == dock && !train.navigation.isActive(), "train waits full ten seconds");
        advance(1);
        train.tick(level);
        check(train.navigation.destination == end && !FlagStop.active(train), "original schedule resumes");
        train.runtime.discardSchedule();
        train.navigation.cancelNavigation();
        train.speed = train.targetSpeed = 0;
        train.setCurrentStation(dock);
        dock.reserveFor(train);
        buy(Perk.TRAIN, 2);
        use(end.getBlockEntityPos(), Items.GREEN_DYE);
        check(train.navigation.destination == end, "idle conductor called");
        arrive(end);
        train.tick(level);
        buy(Perk.TRAIN, 3);
        train.leaveStation();
        front.position = 18;
        car.getTrailingPoint().position = 16;
        train.setCurrentStation(dock);
        dock.reserveFor(train);
        var remote = new TrackGraph();
        var west = new TrackNode(new TrackNodeLocation(26, 80, 1.5).in(level), 1003, new Vec3(0, 1, 0));
        var east = new TrackNode(new TrackNodeLocation(50, 80, 1.5).in(level), 1004, new Vec3(0, 1, 0));
        remote.addNode(west);
        remote.addNode(east);
        remote.putConnection(west, east, new TrackEdge(west, east, null, TrackMaterial.ANDESITE));
        remote.putConnection(east, west, new TrackEdge(east, west, null, TrackMaterial.ANDESITE));
        var stranded = RailheadIntegration.station(level, remote, west, east, dock.getBlockEntityPos().south(5).east(5), 15);
        Create.RAILWAYS.trackNetworks.put(remote.id, remote);
        try {
            train.fuelTicks = 0;
            use(stranded.getBlockEntityPos(), Items.COMPASS);
            check(!train.navigation.isActive() && !FlagStop.active(train), "empty rescue refused");
            stock.setStackInSlot(0, new ItemStack(Items.COAL));
            use(stranded.getBlockEntityPos(), Items.COMPASS);
            check(train.navigation.destination == end && stock.getStackInSlot(0).isEmpty() && train.fuelTicks == 1600, "rescue heads to last connected stop");
            arrive(end);
        } finally {
            Create.RAILWAYS.trackNetworks.remove(remote.id);
        }
    }

    private void arrive(GlobalStation stop) {
        for (int tick = 0; tick < 200 && train.navigation.isActive(); tick++) train.tick(level);
        check(stop.getPresentTrain() == train && train.speed == 0, "native arrival: " + stop.name + ", wheel "
                + train.carriages.get(0).getLeadingPoint().position + ", car " + carriage.blockPosition() + ", speed " + train.speed);
    }
}
