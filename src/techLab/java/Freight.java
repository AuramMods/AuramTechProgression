package art.arcane.auram.playtest;
import art.arcane.auramtechprogression.compat.create.progression.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.items.ItemHandlerHelper;
import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import com.simibubi.create.Create;
import com.simibubi.create.content.schematics.SchematicItem;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.foundation.utility.CreatePaths;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

final class Freight {
    private static final BlockPos CANNON = new BlockPos(18, 103, 6);
    private static final BlockPos DOCK = CANNON.north(2);
    private static final BlockPos BRIDGE = CANNON.south(5);
    private static final BlockPos TRACK = new BlockPos(6, 103, 1);
    private static final Id SKILL = Id.parse("auram:creationist");
    private static final Id POWER = Id.parse("auram:creationist/printer_cadence");
    private static final String PROOF = "build/paid_shot";
    private final ServerLevel level;
    private final ServerPlayer owner;
    private final ServerPlayer other;
    private final TrackGraph graph = new TrackGraph();
    private final TrackNode west;
    private final TrackNode east;
    private final Carriage car;
    private final Train train;
    private final CarriageContraptionEntity entity;
    private final GlobalStation dock;
    private SchematicannonBlockEntity cannon;

    private Freight(ServerLevel level, ServerPlayer builder, ServerPlayer neighbor) {
        this.level = level;
        owner = builder;
        other = neighbor;
        owner.setPos(Vec3.atCenterOf(CANNON.north()));
        west = new TrackNode(new TrackNodeLocation(0, 103, 1.5).in(level), 1001, new Vec3(0, 1, 0));
        east = new TrackNode(new TrackNodeLocation(24, 103, 1.5).in(level), 1002, new Vec3(0, 1, 0));
        graph.addNode(west);
        graph.addNode(east);
        TrackEdge edge = new TrackEdge(west, east, null, TrackMaterial.ANDESITE);
        graph.putConnection(west, east, edge);
        graph.putConnection(east, west, new TrackEdge(east, west, null, TrackMaterial.ANDESITE));
        var bogey = new CarriageBogey((AbstractBogeyBlock<?>) block("small_bogey"), false, new CompoundTag(),
                new TravellingPoint(west, east, edge, 6.5, false), new TravellingPoint(west, east, edge, 4.5, false));
        car = new Carriage(bogey, null, 0);
        train = new Train(UUID.randomUUID(), owner.getUUID(), graph, List.of(car), List.of(), false);
        BlockPos barrel = CANNON.west(4);
        level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
        car.storage.addBlock(level, level.getBlockState(barrel), barrel, BlockPos.ZERO, level.getBlockEntity(barrel));
        var tank = barrel.above();
        level.setBlockAndUpdate(tank, block("fluid_tank").defaultBlockState());
        car.storage.addBlock(level, level.getBlockState(tank), tank, BlockPos.ZERO.above(), level.getBlockEntity(tank));
        car.storage.initialize();
        level.removeBlock(tank, false);
        level.removeBlock(barrel, false);
        var contraption = new CarriageContraption(Direction.EAST);
        contraption.anchor = TRACK;
        contraption.bounds = new AABB(BlockPos.ZERO);
        contraption.blockConductors = Couple.create(true, false);
        contraption.getBlocks().put(BlockPos.ZERO, new StructureTemplate.StructureBlockInfo(BlockPos.ZERO, block("spout").defaultBlockState(), null));
        entity = CarriageContraptionEntity.create(level, contraption);
        entity.setPos(Vec3.atCenterOf(TRACK));
        car.getDimensional(level).entity = new WeakReference<>(entity);
        entity.setCarriage(car);
        car.updateConductors();
        dock = station(DOCK, 18);
        train.setCurrentStation(dock);
        dock.reserveFor(train);
        check(dock.getPresentTrain() == train && car.storage.getMountedItems().getSlots() == 27, "docked barrel");
    }

    static Block block(String path) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:" + path));
    }

    private GlobalStation station(BlockPos pos, double distance) {
        return station(level, graph, west, east, pos, distance);
    }

    static GlobalStation station(ServerLevel level, TrackGraph graph, TrackNode west, TrackNode east, BlockPos pos, double distance) {
        GlobalStation station = EdgePointType.STATION.create();
        station.setId(UUID.randomUUID());
        station.setLocation(Couple.create(west.getLocation(), east.getLocation()), distance);
        station.blockEntityPos = pos;
        station.blockEntityDimension = level.dimension();
        graph.addPoint(EdgePointType.STATION, station);
        level.setBlockAndUpdate(pos, block("track_station").defaultBlockState());
        var tile = (StationBlockEntity) level.getBlockEntity(pos);
        tile.edgePoint = new TrackTargetingBehaviour<>(tile, EdgePointType.STATION) {
            @Override public GlobalStation getEdgePoint() { return station; }
        };
        return station;
    }

    private ItemStack schematic(int length, BlockPos target) throws IOException {
        BlockPos sample = CANNON.west(5).south(3);
        for (int offset = 0; offset < length; offset++) level.setBlockAndUpdate(sample.east(offset), Blocks.STONE.defaultBlockState());
        var template = new StructureTemplate();
        template.fillFromWorld(level, sample, new Vec3i(length, 1, 1), false, Blocks.AIR);
        String file = "bridge" + length + ".nbt";
        var directory = Files.createDirectories(CreatePaths.UPLOADED_SCHEMATICS_DIR.resolve("RailTester"));
        NbtIo.writeCompressed(template.save(new CompoundTag()), directory.resolve(file).toFile());
        ItemStack plan = SchematicItem.create(level, file, "RailTester");
        plan.getOrCreateTag().putBoolean("Deployed", true);
        plan.getOrCreateTag().put("Anchor", NbtUtils.writeBlockPos(target));
        return plan;
    }

    private void load(ItemStack plan) {
        cannon.inventory.setStackInSlot(1, ItemStack.EMPTY);
        cannon.inventory.setStackInSlot(0, plan);
        cannon.state = SchematicannonBlockEntity.State.RUNNING;
        cannon.tick();
        check(cannon.printer.isLoaded(), "loaded schematic: " + cannon.statusMsg);
        cannon.state = SchematicannonBlockEntity.State.RUNNING;
    }

    private void unlock() throws IOException {
        CreationistProgress.discover(owner);
        var profile = AuramAdapt.profile(owner);
        profile.skill(SKILL).addKnowledge(100);
        var locked = profile.learn(POWER, 1, LearnOptions.paying().quietly());
        check(locked.status() == LearnResult.Status.CANCELLED, "no purchase before proof: " + locked.status() + ", power " + profile.maxPower());
        var snapshot = BlockSnapshot.create(level.dimension(), level, CANNON);
        level.setBlockAndUpdate(CANNON, block("schematicannon").defaultBlockState());
        cannon = (SchematicannonBlockEntity) level.getBlockEntity(CANNON);
        check(!ForgeEventFactory.onBlockPlace(owner, snapshot, Direction.UP) && CreationistProgress.owner(cannon) == owner,
                "cannon builder credited by placement");
        level.setBlockAndUpdate(CANNON.west(), Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity) level.getBlockEntity(CANNON.west());
        barrel.setItem(0, new ItemStack(Items.STONE));
        cannon.inventory.setStackInSlot(4, new ItemStack(Items.GUNPOWDER));
        load(schematic(1, BRIDGE.west()));
        cannon.tick();
        check(!CreationistProgress.has(owner, PROOF) && barrel.isEmpty() && !cannon.flyingBlocks.isEmpty(), "debit before proof: " + cannon.statusMsg);
        for (int tick = 0; tick < 50; tick++) cannon.tick();
        check(level.getBlockState(BRIDGE.west()).is(Blocks.STONE) && CreationistProgress.has(owner, PROOF)
                && !CreationistProgress.has(other, PROOF), "paid landing credits only owner");
        check(cannon.remainingFuel == cannon.getShotsPerGunpowder() - 1, "gunpowder cost");
        buy(1, 3);
    }

    private void buy(int rank, int cost) {
        var profile = AuramAdapt.profile(owner);
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(POWER, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && (int) TechLab.call(CreationistAdaptations.class.getName(), "railheadRank", owner) == rank, "rank " + rank + ": " + result.status());
        check(before - profile.skill(SKILL).knowledge() == cost && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0),
                "knowledge and power: " + result.knowledge() + ", " + profile.power() + " vs " + power);
    }

    private void select(BlockPos pos) {
        owner.setShiftKeyDown(true);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(BuiltInRegistries.ITEM.get(CreationistProgress.ICON)));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var click = new PlayerInteractEvent.RightClickBlock(owner, InteractionHand.MAIN_HAND, pos, hit);
        check(MinecraftForge.EVENT_BUS.post(click) && click.getCancellationResult().consumesAction(), "select " + pos);
        owner.setShiftKeyDown(false);
    }

    private void reload() {
        var saved = cannon.saveWithFullMetadata();
        level.removeBlockEntity(CANNON);
        cannon = (SchematicannonBlockEntity) cannon.getType().create(CANNON, level.getBlockState(CANNON));
        level.setBlockEntity(cannon);
        cannon.load(saved);
    }


    static void run(ServerPlayer builder, ServerPlayer dispatcher, ChestBlockEntity source, ItemStack plan) throws IOException {
        var freight = new Freight(builder.serverLevel(),builder,dispatcher);
        Create.RAILWAYS.trains.put(freight.train.id, freight.train);
        try {
            freight.unlock();
            freight.deliver(source, plan);
        } finally {
            Create.RAILWAYS.trains.remove(freight.train.id);
        }
    }

    private void deliver(ChestBlockEntity source, ItemStack plan) {
        plan.getOrCreateTag().put("Anchor",NbtUtils.writeBlockPos(BRIDGE));
        load(plan);
        select(DOCK);
        select(CANNON);
        check(Railhead.linked(cannon), "link to remote cannon");
        int fuel = cannon.remainingFuel;
        var stock = car.storage.getMountedItems();
        train.leaveStation();
        var loading = station(source.getBlockPos().north(),6.5);
        train.setCurrentStation(loading);
        loading.reserveFor(train);
        check(loading.getPresentTrain()==train && entity.blockPosition().closerThan(source.getBlockPos(),8), "train at loading dock");
        for (int slot=0; slot < source.getContainerSize(); slot++) {
            var load = source.removeItemNoUpdate(slot);
            if (!load.isEmpty()) check(ItemHandlerHelper.insertItemStacked(stock,load,false).isEmpty(),"load station freight");
        }
        check(source.isEmpty() && stock.getStackInSlot(0).is(Items.BRICKS) && stock.getStackInSlot(0).getCount()==2
                && stock.getStackInSlot(1).is(Items.COBBLESTONE) && stock.getStackInSlot(1).getCount()==1,"loaded exact order");
        Create.RAILWAYS.trains.remove(train.id);
        for (int tick=0;tick<10;tick++) cannon.tick();
        check(cannon.missingItem!=null && cannon.flyingBlocks.isEmpty() && level.isEmptyBlock(BRIDGE),"absent train waits " + cannon.statusMsg);
        Create.RAILWAYS.trains.put(train.id,train);
        buy(2,3);
        train.derailed=true;
        reload();
        for (int tick=0;tick<10;tick++) cannon.tick();
        TechLab.call("art.arcane.auramtechprogression.compat.networking.WorkOrder", "tick", other);
        check(cannon.missingItem!=null && !train.navigation.isActive() && cannon.flyingBlocks.isEmpty() && fuel==cannon.remainingFuel
                && stock.getStackInSlot(0).getCount()==2 && stock.getStackInSlot(1).getCount()==1 && source.isEmpty(),"derailed train leaves one outstanding order");
        train.derailed=false;
        reload();
        for (int tick=0;tick<20 && !train.navigation.isActive();tick++) cannon.tick();
        check(train.navigation.destination==dock, "recall failed " + cannon.statusMsg);
        train.tick(level);
        check(train.speed>0 && train.getCurrentStation()==null, "freight departed");
        double start=car.getLeadingPoint().position;
        for (int step=0;step<300 && train.navigation.isActive();step++) {
            check(stock.getStackInSlot(0).getCount()==2 && stock.getStackInSlot(1).getCount()==1, "cargo in motion");
            train.tick(level);
        }
        check(dock.getPresentTrain()==train && train.speed==0 && car.getLeadingPoint().position>start+10,"arrival at far station " + car.getLeadingPoint().position);
        reload();
        for (int tick=0;tick<180;tick++) cannon.tick();
        check(level.getBlockState(BRIDGE).is(Blocks.BRICKS) && level.getBlockState(BRIDGE.east()).is(Blocks.COBBLESTONE)
                && level.getBlockState(BRIDGE.east(2)).is(Blocks.BRICKS) && stock.getStackInSlot(0).isEmpty() && stock.getStackInSlot(1).isEmpty()
                && source.isEmpty() && cannon.flyingBlocks.isEmpty() && fuel-cannon.remainingFuel==3,"pair:851 three paid blocks, empty train and station " + cannon.statusMsg);
        select(CANNON);
    }

    private static void check(boolean passed,String label) {
        Playtest.check(passed,label);
        TechLab.observed(label);
    }
}
