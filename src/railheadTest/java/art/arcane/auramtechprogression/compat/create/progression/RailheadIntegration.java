package art.arcane.auramtechprogression.compat.create.progression;

import art.arcane.adapt.api.AdaptApi;
import art.arcane.adapt.api.addon.AdaptAddon;
import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.api.policy.AdaptPolicies;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.Create;
import com.simibubi.create.content.schematics.SchematicItem;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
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
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.foundation.utility.CreatePaths;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class RailheadIntegration {
    private static final BlockPos CANNON = new BlockPos(8, 80, 5);
    private static final BlockPos DOCK = CANNON.north(2);
    private static final BlockPos BRIDGE = CANNON.south(5);
    private static final BlockPos OUTPOST = CANNON.east(512);
    private static RailheadIntegration outpost;
    private static int evictionDeadline;
    private static boolean unloaded;
    private static final BlockPos TRACK = new BlockPos(11, 80, 1);
    private static final Id SKILL = Id.parse("auram:creationist");
    private static final Id POWER = Id.parse("auram:creationist/printer_cadence");
    private static final String PROOF = "build/paid_shot";
    private static int suppliedAt;
    static boolean preview;
    private static ServerPlayer builder;
    private static ServerPlayer neighbor;
    private static BlockPos denied;
    private static int denials;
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

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        public static final class FixturePower {}

        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (TechPlaytest.selected("Railhead")) event.enqueueWork(() -> {
                TechPlaytest.bootstrap();
                AdaptApi.addons().install(new AdaptAddon() {
                    @Override public String namespace() { return "railheadtest"; }
                    @Override public void register(ContentRegistrar registrar) {
                        var section = registrar.playerSection("power", FixturePower.class, FixturePower::new);
                        AdaptPolicies.powerBonus(section, ignored -> 7);
                    }
                });
            });
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!TechPlaytest.selected("Railhead") || event.phase != TickEvent.Phase.END) return;
        int ticks = event.getServer().getTickCount();
        if (ticks < 10) return;
        try {
            if (outpost != null) {
                if (ticks >= evictionDeadline) throw new AssertionError("Outpost never unloaded");
                if (!unloaded || outpost.level.hasChunkAt(OUTPOST)) return;
                outpost.resumeShot();
                TechPlaytest.finish("Railhead", null);
                LogUtils.getLogger().info("RAILHEAD PASS");
                event.getServer().halt(false);
                return;
            }
            if (builder == null) {
                builder = join(event.getServer().overworld(), "RailTester");
                neighbor = join(event.getServer().overworld(), "RailNeighbor");
                return;
            }
            var position = Vec3.atCenterOf(CANNON.north());
            if (!TechPlaytest.ready(builder, position) | !TechPlaytest.ready(neighbor, position)) return;
            if (ModList.get().isLoaded("ae2") && suppliedAt == 0) {
                BridgeOrder.prepare(neighbor, CANNON);
                suppliedAt = ticks;
                return;
            }
            if (ticks < suppliedAt + 50 || ticks % 2 != 0) return;
            builder.setPos(position);
            neighbor.setPos(position);
            var fixture = new RailheadIntegration(event.getServer().overworld());
            Create.RAILWAYS.trains.put(fixture.train.id, fixture.train);
            try {
                fixture.unlock();
                fixture.payment();
                fixture.print();
                fixture.drive();
            } finally {
                Create.RAILWAYS.trains.remove(fixture.train.id);
            }
            var workshop = new RailheadIntegration(event.getServer().overworld());
            Create.RAILWAYS.trains.put(workshop.train.id, workshop.train);
            try {
                new CreationistIntegration(builder, neighbor, workshop.train, workshop.entity, workshop.dock).run();
                workshop.migration();
            } finally {
                Create.RAILWAYS.trains.remove(workshop.train.id);
            }
            outpost = new RailheadIntegration(event.getServer().overworld(), OUTPOST.north(2));
            Create.RAILWAYS.trains.put(outpost.train.id, outpost.train);
            try {
                outpost.suspendShot();
            } finally {
                Create.RAILWAYS.trains.remove(outpost.train.id);
            }
            evictionDeadline = ticks + 600;
            return;
        } catch (Throwable failure) {
            LogUtils.getLogger().error("RAILHEAD FAIL", failure);
            TechPlaytest.finish("Railhead", failure);
        }
        event.getServer().halt(false);
    }

    @SubscribeEvent
    public static void unloaded(ChunkEvent.Unload event) {
        if (outpost != null && event.getLevel() == outpost.level && event.getChunk().getPos().equals(new ChunkPos(OUTPOST))) {
            unloaded = true;
        }
    }

    private void suspendShot() throws IOException {
        var target = OUTPOST.south(5);
        var home = owner.position();
        owner.setPos(Vec3.atCenterOf(OUTPOST.north()));
        entity.setPos(Vec3.atCenterOf(OUTPOST.north(4)));
        level.setBlockAndUpdate(OUTPOST, block("schematicannon").defaultBlockState());
        cannon = (SchematicannonBlockEntity) level.getBlockEntity(OUTPOST);
        cannon.getPersistentData().putUUID("auram.creationist.owner", owner.getUUID());
        cannon.inventory.setStackInSlot(4, new ItemStack(Items.GUNPOWDER));
        var stock = car.storage.getMountedItems();
        stock.setStackInSlot(0, new ItemStack(Items.STONE, 2));
        load(schematic(1, target));
        select(dock.getBlockEntityPos());
        select(OUTPOST);
        for (int step = 0; step < 20 && cannon.flyingBlocks.isEmpty(); step++) cannon.tick();
        check(Railhead.linked(cannon) && cannon.flyingBlocks.size() == 1 && stock.getStackInSlot(0).getCount() == 1,
                "outpost paid for one shot: " + cannon.statusMsg);
        var claim = FTBChunksAPI.api().claimAsPlayer(other, level.dimension(), new ChunkPos(target), false);
        check(claim.isSuccess() && !Railhead.access(owner, target, true), "claim after launch");
        for (int step = 0; step < 40; step++) cannon.tick();
        check(level.isEmptyBlock(target) && cannon.flyingBlocks.size() == 1, "claim suspends paid impact");
        cannon.setChanged();
        owner.setPos(home);
    }

    private void resumeShot() {
        var target = OUTPOST.south(5);
        level.getChunk(OUTPOST);
        var restored = (SchematicannonBlockEntity) level.getBlockEntity(OUTPOST);
        check(restored != null && restored != cannon && Railhead.linked(restored) && restored.flyingBlocks.size() == 1,
                "unloaded outpost restored one paid flight");
        restored.tick();
        check(level.isEmptyBlock(target) && restored.flyingBlocks.size() == 1, "claim still protects the reloaded target");
        FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, target)).unclaim(other.createCommandSourceStack(), false);
        for (int step = 0; step < 60; step++) restored.tick();
        check(level.getBlockState(target).is(Blocks.STONE) && restored.flyingBlocks.isEmpty()
                && restored.remainingFuel == restored.getShotsPerGunpowder() - 1
                && car.storage.getMountedItems().getStackInSlot(0).getCount() == 1, "one impact after chunk reload, no second debit");
    }

    @SubscribeEvent
    public static void deny(BlockEvent.EntityPlaceEvent event) {
        if (event.getPos().equals(denied)) {
            denials++;
            event.setCanceled(true);
        }
    }

    private RailheadIntegration(ServerLevel level) {
        this(level, DOCK);
    }

    private RailheadIntegration(ServerLevel level, BlockPos stationPos) {
        this.level = level;
        owner = builder;
        other = neighbor;
        owner.setPos(Vec3.atCenterOf(CANNON.north()));
        west = new TrackNode(new TrackNodeLocation(0, 80, 1.5).in(level), 1001, new Vec3(0, 1, 0));
        east = new TrackNode(new TrackNodeLocation(24, 80, 1.5).in(level), 1002, new Vec3(0, 1, 0));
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
        dock = station(stationPos, 18);
        train.setCurrentStation(dock);
        dock.reserveFor(train);
        check(dock.getPresentTrain() == train && car.storage.getMountedItems().getSlots() == 27, "docked barrel");
    }

    private static ServerPlayer join(ServerLevel level, String name) throws IOException {
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        if (name.equals("RailNeighbor")) {
            var save = art.arcane.adapt.AdaptEnvironment.storageFile("players", player.getUUID() + ".json").toPath();
            java.nio.file.Files.createDirectories(save.getParent());
            java.nio.file.Files.writeString(save, "{}", java.nio.file.StandardOpenOption.CREATE_NEW);
            var persisted = new CompoundTag();
            var history = new CompoundTag();
            history.putBoolean(PROOF, true);
            persisted.put("auram.creationist", history);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        }
        TechPlaytest.join(player, packet -> {
            if (player == builder && packet instanceof ClientboundSystemChatPacket chat && chat.content().getString().contains("Next: ")) preview = true;
            if (player == neighbor && packet instanceof ClientboundSystemChatPacket chat
                    && BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).getNamespace().equals("ae2")) {
                LogUtils.getLogger().info("Dispatcher: {}", chat.content().getString());
            }
        });
        if (name.equals("RailNeighbor")) {
            player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound("auram.creationist").remove(PROOF);
        }
        return player;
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

    private void migration() {
        CreationistProgress.discover(other);
        var profile = AuramAdapt.profile(other);
        profile.skill(SKILL).addKnowledge(10);
        check(profile.hasLegacyUnlock(POWER) && !AuramAdapt.profile(owner).hasLegacyUnlock(POWER),
                "legacy provider imports only the pre-login receipt");
        check(!profile.hasLegacyUnlock(Id.parse("auram:creationist/millstone_clock")), "missing legacy proof stays locked");
        check(!CreationistProgress.has(other, PROOF) && CreationistAdaptations.railheadRank(other) == 0,
                "legacy proof alone grants no active rank");
        var learned = profile.learn(POWER, 1, LearnOptions.paying().quietly());
        check(learned.succeeded() && CreationistAdaptations.railheadRank(other) == 1,
                "legacy proof permits purchase and activation: " + learned.status());
        other.getAbilities().mayBuild = false;
        check(CreationistAdaptations.railheadRank(other) == 0, "legacy proof cannot override build permission");
        other.getAbilities().mayBuild = true;
    }

    private void unlock() throws IOException {
        CreationistProgress.discover(owner);
        var profile = AuramAdapt.profile(owner);
        profile.skill(SKILL).addKnowledge(100);
        var locked = TechPlaytest.locked(owner, SKILL, POWER);
        check(locked.status() == LearnResult.Status.CANCELLED, "no purchase before proof: " + locked.status() + ", power " + profile.maxPower());
        level.setBlockAndUpdate(CANNON, block("schematicannon").defaultBlockState());
        cannon = (SchematicannonBlockEntity) level.getBlockEntity(CANNON);
        cannon.getPersistentData().putUUID("auram.creationist.owner", owner.getUUID());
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
    }

    private void buy(int rank, int cost) {
        var profile = AuramAdapt.profile(owner);
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(POWER, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && CreationistAdaptations.railheadRank(owner) == rank, "rank " + rank + ": " + result.status());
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

    private void payment() {
        var stock = car.storage.getMountedItems();
        var stone = new ItemRequirement(ItemRequirement.ItemUseType.CONSUME, Items.STONE).getRequiredItems().get(0);
        stock.setStackInSlot(0, new ItemStack(Items.STONE));
        check(RailheadCargo.plan(List.of(stock), List.of(stone, stone)) == null, "no double reservation");
        stock.setStackInSlot(1, new ItemStack(Items.STONE));
        var payment = RailheadCargo.plan(List.of(stock), List.of(stone, stone));
        stock.setStackInSlot(1, ItemStack.EMPTY);
        check(!payment.pay() && stock.getStackInSlot(0).getCount() == 1 && stock.getStackInSlot(1).isEmpty(), "partial payment restored");
        stock.setStackInSlot(0, new ItemStack(Items.SHEARS));
        var shears = new ItemRequirement(ItemRequirement.ItemUseType.DAMAGE, Items.SHEARS);
        check(RailheadCargo.plan(List.of(stock), shears.getRequiredItems()).pay() && stock.getStackInSlot(0).getDamageValue() == 1,
                "tool wears once");
    }

    private void reload() {
        var saved = cannon.saveWithFullMetadata();
        level.removeBlockEntity(CANNON);
        cannon = (SchematicannonBlockEntity) cannon.getType().create(CANNON, level.getBlockState(CANNON));
        level.setBlockEntity(cannon);
        cannon.load(saved);
    }

    private void print() throws IOException {
        load(schematic(3, BRIDGE));
        TechPlaytest.unlock(owner, POWER, () -> buy(1, 3), () -> CreationistAdaptations.railheadRank(owner), () -> {
            select(DOCK);
            select(CANNON);
            return !Railhead.linked(cannon);
        });
        select(DOCK);
        select(CANNON);
        check(Railhead.linked(cannon), "link");
        var stock = car.storage.getMountedItems();
        GlobalStation source = station(DOCK.west(4), 6.5);
        Runnable verifyOrder = null;
        if (ModList.get().isLoaded("ae2")) {
            stock.extractItem(0, 1, false);
            train.leaveStation();
            verifyOrder = BridgeOrder.supply(other, CANNON, source.getBlockEntityPos().east(), stock, () -> {
                for (int tick = 0; tick < 40; tick++) cannon.tick();
                check(cannon.missingItem != null && stock.getStackInSlot(0).isEmpty() && level.isEmptyBlock(BRIDGE), "no phantom cargo while train absent");
                train.setCurrentStation(source);
                source.reserveFor(train);
                check(source.getPresentTrain() == train, "freight car docked at the ME station");
            });
            train.navigation.startNavigation(train.navigation.findPathTo(dock, 256));
            for (int tick = 0; tick < 200 && train.navigation.isActive(); tick++) train.tick(level);
            check(dock.getPresentTrain() == train && train.speed == 0 && stock.getStackInSlot(0).getCount() == 3
                    && level.isEmptyBlock(BRIDGE), "native freight arrival with three ME blocks");
            level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + 21);
        } else {
            stock.setStackInSlot(0, new ItemStack(Items.STONE, 3));
        }
        int version = car.storage.getVersion();
        int fuel = cannon.remainingFuel;
        for (int tick = 0; tick < 10 && cannon.flyingBlocks.isEmpty(); tick++) cannon.tick();
        check(stock.getStackInSlot(0).getCount() == 2 && car.storage.getVersion() > version, "freight debit: " + cannon.statusMsg);
        reload();
        check(cannon.flyingBlocks.size() == 1 && Railhead.linked(cannon), "in-flight reload");
        train.leaveStation();
        cannon.skipMissing = true;
        var barrel = (BarrelBlockEntity) level.getBlockEntity(CANNON.west());
        barrel.setItem(0, new ItemStack(Items.STONE));
        for (int tick = 0; tick < 40; tick++) cannon.tick();
        check(cannon.missingItem != null && !train.navigation.isActive() && !barrel.isEmpty() && level.getBlockState(BRIDGE).is(Blocks.STONE)
                && level.isEmptyBlock(BRIDGE.east()) && stock.getStackInSlot(0).getCount() == 2, "rank I stops on departure");
        buy(2, 3);
        car.getLeadingPoint().position = 6.5;
        car.getTrailingPoint().position = 4.5;
        train.setCurrentStation(source);
        source.reserveFor(train);
        reload();
        owner.setPos(Vec3.atCenterOf(CANNON.west(40)));
        for (int tick = 0; tick < 6; tick++) cannon.tick();
        check(!train.navigation.isActive() && stock.getStackInSlot(0).getCount() == 2, "distant owner cannot recall");
        owner.setPos(Vec3.atCenterOf(CANNON.north()));
        level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + 21);
        check(graph.removePoint(EdgePointType.STATION, dock.id) == dock, "disconnect destination");
        for (int tick = 0; tick < 40; tick++) cannon.tick();
        check(cannon.missingItem != null && !train.navigation.isActive() && train.getCurrentStation() == source
                && stock.getStackInSlot(0).getCount() == 2 && level.isEmptyBlock(BRIDGE.east()), "broken route leaves freight and request intact");
        if (verifyOrder != null) verifyOrder.run();
        graph.addPoint(EdgePointType.STATION, dock);
        level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + 201);
        for (int tick = 0; tick < 10 && !train.navigation.isActive(); tick++) cannon.tick();
        check(train.navigation.destination == dock && stock.getStackInSlot(0).getCount() == 2, "rank II recall: " + cannon.statusMsg);
        train.tick(level);
        check(train.speed > 0 && train.getCurrentStation() == null, "train departs under native navigation");
        for (int tick = 0; tick < 200 && train.navigation.isActive(); tick++) train.tick(level);
        check(dock.getPresentTrain() == train && train.speed == 0, "native arrival");
        level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + 21);
        for (int tick = 0; tick < 100; tick++) {
            cannon.tick();
            if (cannon.inventory.getStackInSlot(0).isEmpty() && cannon.flyingBlocks.isEmpty()) break;
        }
        check(level.getBlockState(BRIDGE.east()).is(Blocks.STONE) && level.getBlockState(BRIDGE.east(2)).is(Blocks.STONE)
                && stock.getStackInSlot(0).isEmpty() && fuel - cannon.remainingFuel == 3 && !barrel.isEmpty(), "reload and return: three paid blocks");
        select(CANNON);
        check(!Railhead.linked(cannon), "unlink");
        if (verifyOrder != null) {
            barrel.clearContent();
            cannon.skipMissing = false;
            var extension = BRIDGE.east(3);
            load(schematic(2, extension));
            BridgeOrder.follow(other, cannon, extension);
        }
    }

    private void drive() {
        train.leaveStation();
        entity.setPos(Vec3.atCenterOf(TRACK));
        owner.setPos(Vec3.atCenterOf(TRACK.above()));
        entity.setControllingPlayer(owner.getUUID());
        var track = TrackMaterial.ANDESITE.getBlock();
        owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(track));
        var stock = car.storage.getMountedItems();
        stock.setStackInSlot(0, new ItemStack(track));
        for (int offset = -5; offset < 4; offset++) level.setBlockAndUpdate(TRACK.east(offset), track.defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.XO));
        var rails = TrackPropagator.onRailAdded(level, TRACK, level.getBlockState(TRACK));
        var ends = rails.getNodes().stream().sorted(java.util.Comparator.comparingDouble(node -> node.getLocation().x)).toList();
        var start = rails.locateNode(ends.get(0));
        var end = rails.locateNode(ends.get(1));
        train.graph = rails;
        train.forEachTravellingPoint(point -> {
            point.node1 = start;
            point.node2 = end;
            point.edge = rails.getConnectionsFrom(start).get(end);
            point.position = (point == car.getLeadingPoint() ? 11.5 : 9.5) - ends.get(0).getLocation().x;
        });
        train.manualTick = true;
        train.speed = 0.25;
        train.tick(level);
        check(level.isEmptyBlock(TRACK.east(4)) && !stock.getStackInSlot(0).isEmpty(), "rank II cannot lay track");
        buy(3, 4);
        train.manualTick = true;
        train.tick(level);
        check(level.getBlockState(TRACK.east(4)).is(track) && stock.getStackInSlot(0).isEmpty(),
                "one track placed and paid: wheel " + car.getLeadingPoint().position + ", speed " + train.speed);
        var extended = TRACK.east(4);
        check(level.getBlockTicks().hasScheduledTick(extended, track), "graph update scheduled");
        track.tick(level.getBlockState(extended), level, extended, level.random);
        train.earlyTick(level);
        check(train.graph != null && !train.derailed && train.graph.getNodes().stream().anyMatch(node -> node.getLocation().x >= 16),
                "train on extended Create graph");
        for (int tick = 0; tick < 8 && train.speed > 0; tick++) {
            train.manualTick = true;
            train.tick(level);
        }
        check(train.speed == 0 && level.isEmptyBlock(TRACK.east(5)), "empty car stops train");
        stock.setStackInSlot(0, new ItemStack(track));
        denied = TRACK.east(5);
        train.speed = 0.25;
        train.manualTick = true;
        train.tick(level);
        check(denials == 1 && train.speed == 0 && level.isEmptyBlock(denied) && stock.getStackInSlot(0).getCount() == 1, "Forge denial rolls back");
        denied = null;
        train.earlyTick(level);
        check(!train.derailed && train.graph != null, "still attached after rollback");
        var claim = FTBChunksAPI.api().claimAsPlayer(other, level.dimension(), new ChunkPos(TRACK.east(5)), false);
        train.speed = 0.25;
        train.manualTick = true;
        train.tick(level);
        check(claim.isSuccess() && !Railhead.access(owner, TRACK.east(5), true) && train.speed == 0
                && level.isEmptyBlock(TRACK.east(5)) && stock.getStackInSlot(0).getCount() == 1,
                "FTB claim: " + claim.getResultId() + ", speed " + train.speed + ", access " + Railhead.access(owner, TRACK.east(5), true));
        FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, TRACK.east(5))).unclaim(other.createCommandSourceStack(), false);
    }

    static void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
        LogUtils.getLogger().info("RAILHEAD OK {}", label);
    }
}
