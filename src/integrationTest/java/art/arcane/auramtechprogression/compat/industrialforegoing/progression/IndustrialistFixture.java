package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.engine.player.EnginePlayerProfile;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auramprogression.AuramProgression;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import art.arcane.auramtechprogression.mixin.industrialforegoing.progression.BiofuelAccess;
import art.arcane.auramtechprogression.mixin.industrialforegoing.progression.LaserAccess;
import com.buuz135.industrial.api.transporter.TransporterTypeFactory.TransporterAction;
import com.buuz135.industrial.block.agriculturehusbandry.tile.HydroponicBedTile;
import com.buuz135.industrial.block.core.tile.LatexProcessingUnitTile;
import com.buuz135.industrial.block.generator.tile.BioReactorTile;
import com.buuz135.industrial.block.resourceproduction.tile.OreLaserBaseTile;
import com.buuz135.industrial.block.transportstorage.tile.TransporterTile;
import com.buuz135.industrial.item.MobImprisonmentToolItem;
import com.buuz135.industrial.item.infinity.ItemInfinity;
import com.buuz135.industrial.item.infinity.item.ItemInfinityDrill;
import com.buuz135.industrial.module.ModuleCore;
import com.buuz135.industrial.module.ModuleTransportStorage;
import com.hrznstudio.titanium.component.bundle.LockableInventoryBundle;
import com.hrznstudio.titanium.component.fluid.SidedFluidTankComponent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class IndustrialistFixture {
    private static final Id SKILL = Id.parse("auram:industrialist");
    private static final List<String> messages = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static BlockPos base;
    private static int ticks;

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testIndustrialist") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testIndustrialist") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Industrialist");
                    visitor = join(server, "Neighbor");
                    base = new BlockPos(3, 165, 6);
                    player.teleportTo(3, 165, 6);
                    player.setNoGravity(true);
                }
                case 35 -> {
                    for (var actor : List.of(player, visitor)) {
                        var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
                        AuramSkills.assign(actor, IndustrialistProgress.SKILL);
                        profile.runtime().getData().giveMasterXp(10000);
                        profile.skill(SKILL).addKnowledge(90);
                    }
                    setUp();
                }
                default -> {
                    if (ticks > 35) run(server);
                    if (ticks > 1600) throw new AssertionError("fixture timed out");
                }
            }
        } catch (Throwable error) {
            LogUtils.getLogger().error("T07 FAIL at tick " + ticks, error);
            server.halt(false);
        }
    }

    private static ServerPlayer join(MinecraftServer server, String name) {
        var actor = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.randomUUID(), name));
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {
                if (actor == player && packet instanceof ClientboundSystemChatPacket chat && !chat.overlay()) {
                    messages.add(chat.content().getString());
                }
            }

            @Override
            public SocketAddress getRemoteAddress() {
                return new InetSocketAddress("127.0.0.1", 10000);
            }
        };
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, actor);
        return actor;
    }

    private static Id id(String path) {
        return Id.parse("auram:industrialist/" + path);
    }

    private static ItemStack item(String path) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation("industrialforegoing", path)));
        check(!stack.isEmpty(), path);
        return stack;
    }

    private static BlockEntity machine(BlockPos pos, String path) {
        var level = player.serverLevel();
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        level.setBlock(pos, ((BlockItem) item(path).getItem()).getBlock().defaultBlockState(), 3);
        check(!ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP), path + " place");
        return level.getBlockEntity(pos);
    }

    private static Object field(Object tile, String name) throws Exception {
        var field = tile.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(tile);
    }

    private static void done(Id perk) {
        denied(visitor, perk);
        check(AuramAdapt.profile(player).unlearn(perk, 0, LearnOptions.paying()).succeeded(), "refund");
    }

    private static void setUp() {
        for (String path : List.of("rubber_recovery", "chamber_timing", "waterwise_beds", "laser_economy", "diverse_brew", "freight_batching", "charge_recovery")) denied(player, id(path));
    }

    private static void run(MinecraftServer server) throws Exception {
        if (player.level().getGameTime() % 4 != 0) return;
        if (deliveryTick == 0) {
            rubber();
            rescue();
            farm();
            laser();
            dispatch();
            deliveryTick = ticks + 8;
            return;
        }
        if (ticks < deliveryTick) return;
        refinery();
        house();
        tunnel();
        LogUtils.getLogger().info("T07 PASS tick {}: 21 ranks, rubber door, healed pig, moving tray, water row, laser swap, Biofuel, crate exchange, drill seals", ticks);
        server.halt(false);
    }

    private static void rubber() throws Exception {
        var level = player.serverLevel();
        var perk = id("rubber_recovery");
        var unit = (LatexProcessingUnitTile) machine(base, "latex_processing_unit");
        ((SidedFluidTankComponent<?>) field(unit, "latex")).fillForced(new FluidStack(ModuleCore.LATEX.getSourceFluid().get(), 750), FluidAction.EXECUTE);
        ((SidedFluidTankComponent<?>) field(unit, "water")).fillForced(new FluidStack(Fluids.WATER, 500), FluidAction.EXECUTE);
        unit.getEnergyStorage().receiveEnergy(50000, false);
        for (int index = 0; index < 1000 && unit.canIncrease(); index++) unit.getProgressBar().tickBar();
        check(!unit.canIncrease(), "latex finish");
        buy(perk, 1);
        var wall = base.east(2);
        level.setBlock(wall, Blocks.STONE.defaultBlockState(), 3);
        for (int row = 1; row <= 3; row++) for (int col = -1; col <= 1; col++) level.setBlock(wall.above(row).east(col), Blocks.WATER.defaultBlockState(), 2);
        hands(item("latex_bucket"), ItemStack.EMPTY);
        check(tap(wall).contains("Sealed 1"), "plug");
        buy(perk, 2);
        hands(item("latex_bucket"), ItemStack.EMPTY);
        check(tap(wall.above()).contains("Sealed 3"), "sheet");
        buy(perk, 3);
        hands(new ItemStack(Items.SHEARS), ItemStack.EMPTY);
        tap(wall.above());
        check(level.getBlockState(wall.above()).getValue(DoorBlock.OPEN), "door open");
        tap(wall.above());
        check(!level.getBlockState(wall.above()).getValue(DoorBlock.OPEN), "door closed");
        done(perk);
    }

    private static ItemStack patient() {
        var pig = EntityType.PIG.create(player.level());
        pig.moveTo(player.getX(), player.getY(), player.getZ() + 1);
        player.level().addFreshEntity(pig);
        pig.setHealth(4);
        pig.setSecondsOnFire(4);
        var tool = item("mob_imprisonment_tool");
        hands(tool, ItemStack.EMPTY);
        ((MobImprisonmentToolItem) tool.getItem()).interactLivingEntity(tool, player, pig, InteractionHand.MAIN_HAND);
        check(pig.isRemoved(), "capture");
        return tool;
    }

    private static void rescue() {
        var perk = id("chamber_timing");
        check(patient().getTag().getFloat("Health") == 4, "stock capture");
        buy(perk, 1);
        var saved = patient();
        check(saved.getTag().getFloat("Health") == 6 && saved.getTag().getShort("Fire") == 0, "stasis");
        buy(perk, 2);
        var pos = base.west(2);
        player.level().setBlock(pos, Blocks.BARREL.defaultBlockState(), 3);
        var pen = (BarrelBlockEntity) player.level().getBlockEntity(pos);
        hands(item("mob_imprisonment_tool"), ItemStack.EMPTY);
        tap(pos);
        var sent = patient();
        check(player.getMainHandItem().isEmpty() && pen.getItem(0) == sent, "send");
        buy(perk, 3);
        RescueCapsule.tick(player);
        check(!pen.isEmpty(), "no free treatment");
        pen.setItem(1, new ItemStack(Items.WHEAT));
        RescueCapsule.tick(player);
        var healed = player.getInventory().items.stream().filter(stack -> stack.getItem() instanceof MobImprisonmentToolItem).findFirst().orElseThrow();
        check(healed.getTag().getFloat("Health") == 10 && pen.isEmpty(), "heal");
        check(((MobImprisonmentToolItem) healed.getItem()).release(player, pos, Direction.UP, player.level(), healed), "release");
        done(perk);
    }

    private static void plant(BlockPos pos, Direction face) {
        var event = new RightClickBlock(player, InteractionHand.MAIN_HAND, pos, new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
        MinecraftForge.EVENT_BUS.post(event);
        check(event.isCanceled(), "unpack");
    }

    private static void farm() {
        var perk = id("waterwise_beds");
        var level = player.serverLevel();
        var pos = base.south(4);
        var bed = (HydroponicBedTile) machine(pos, "hydroponic_bed");
        bed.getWater().fillForced(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        bed.getEther().fillForced(new FluidStack(ModuleCore.ETHER.getSourceFluid().get(), 10), FluidAction.EXECUTE);
        bed.getEnergyStorage().receiveEnergy(10000, false);
        level.setBlock(pos.above(), Blocks.WHEAT.defaultBlockState(), 3);
        bed.work();
        int age = level.getBlockState(pos.above()).getValue(CropBlock.AGE);
        check(age > 0, "native growth");
        int power = bed.getEnergyStorage().getEnergyStored();
        buy(perk, 1);
        hands(new ItemStack(Items.BOWL), ItemStack.EMPTY);
        tap(pos);
        check(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()), "lift");
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        plant(pos.below(), Direction.UP);
        bed = (HydroponicBedTile) level.getBlockEntity(pos);
        check(bed.getWater().getFluidAmount() == 990 && bed.getEnergyStorage().getEnergyStored() == power, "bed preserved");
        buy(perk, 2);
        hands(new ItemStack(Items.BOWL), ItemStack.EMPTY);
        tap(pos);
        var cart = new MinecartChest(level, pos.getX(), pos.getY(), pos.getZ());
        level.addFreshEntity(cart);
        cart.setItem(0, player.getMainHandItem());
        hands(ItemStack.EMPTY, ItemStack.EMPTY);
        cart.setDeltaMovement(0.2, 0, 0);
        player.tickCount = 100;
        FloatingFarm.tick(player);
        var tray = cart.removeItemNoUpdate(0);
        cart.discard();
        hands(tray, ItemStack.EMPTY);
        plant(pos.below(), Direction.UP);
        bed = (HydroponicBedTile) level.getBlockEntity(pos);
        check(level.getBlockState(pos.above()).getValue(CropBlock.AGE) == age + 1 && bed.getWater().getFluidAmount() == 980
                && bed.getEnergyStorage().getEnergyStored() == power - 1000, "paid transit");
        var second = pos.west();
        var spare = (HydroponicBedTile) machine(second, "hydroponic_bed");
        spare.getWater().fillForced(new FluidStack(Fluids.WATER, 990), FluidAction.EXECUTE);
        spare.getEnergyStorage().receiveEnergy(power, false);
        level.setBlock(second.above(), Blocks.WHEAT.defaultBlockState(), 3);
        hands(new ItemStack(Items.BOWL), ItemStack.EMPTY);
        tap(second);
        var boat = new ChestBoat(level, second.getX(), second.getY(), second.getZ());
        level.addFreshEntity(boat);
        boat.setItem(0, player.getMainHandItem());
        hands(ItemStack.EMPTY, ItemStack.EMPTY);
        boat.setDeltaMovement(0.2, 0, 0);
        enabled(perk, false);
        FloatingFarm.tick(player);
        enabled(perk, true);
        player.tickCount += 100;
        FloatingFarm.tick(player);
        player.getInventory().setItem(20, boat.removeItemNoUpdate(0));
        boat.discard();
        buy(perk, 3);
        var tank = machine(pos.east(3), "simple_black_hole_tank");
        var source = tank.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElseThrow(AssertionError::new);
        check(source.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000, "tank fill");
        hands(new ItemStack(Items.BOWL), ItemStack.EMPTY);
        tap(pos.east(3));
        tap(pos);
        player.setYRot(0);
        level.setBlock(second, Blocks.WATER.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.WATER.defaultBlockState(), 3);
        level.setBlock(pos.north(), Blocks.STONE.defaultBlockState(), 3);
        plant(pos.north(), Direction.SOUTH);
        var boatBed = (HydroponicBedTile) level.getBlockEntity(second);
        check(boatBed != null && boatBed.getWater().getFluidAmount() == 980 && boatBed.getEnergyStorage().getEnergyStored() == power - 1000
                && level.getBlockState(second.above()).getValue(CropBlock.AGE) == 1, "boat grew only when enabled");
        FloatingFarm.tick(player);
        check(((HydroponicBedTile) level.getBlockEntity(pos)).getWater().getFluidAmount() == 1000
                && boatBed.getWater().getFluidAmount() == 1000 && source.getFluidInTank(0).getAmount() == 960, "shared tank feed");
        FloatingFarm.tick(player);
        check(source.getFluidInTank(0).getAmount() == 960, "full beds stop drawing");
        LogUtils.getLogger().info("T07 cart and boat: each grew once, two beds received 20 mB each, tank has 960 mB");
        done(perk);
    }

    private static void laser() throws Exception {
        var perk = id("laser_economy");
        var pos = base.north(4);
        var baseTile = (OreLaserBaseTile) machine(pos, "ore_laser_base");
        var settings = new CompoundTag();
        settings.putInt("OL_miningDepth", 10);
        baseTile.loadSettings(player, settings);
        var operation = baseTile.getClass().getDeclaredMethod("onWork");
        operation.setAccessible(true);
        operation.invoke(baseTile);
        var access = (LaserAccess) baseTile;
        var target = access.auram$output().getStackInSlot(0).copy();
        check(!target.isEmpty(), "laser work");
        buy(perk, 1);
        hands(item("laser_lens15"), item("laser_lens12"));
        check(tap(pos).contains("Coal"), "coal");
        buy(perk, 2);
        check(tap(pos).contains("Iron"), "iron");
        buy(perk, 3);
        hands(item("laser_lens12"), target);
        tap(pos);
        LaserProspectus.tick(player);
        check(FieldWorkshop.is(access.auram$lenses().getStackInSlot(0), "laser_lens12"), "swap");
        done(perk);
    }

    private static void refinery() throws Exception {
        var perk = id("diverse_brew");
        var pos = base.east(5);
        var reactor = (BioReactorTile) machine(pos, "bioreactor");
        var inventory = ((LockableInventoryBundle<?>) field(reactor, "input")).getInventory();
        inventory.setStackInSlot(0, new ItemStack(Items.CARROT, 3));
        inventory.setStackInSlot(1, new ItemStack(Items.POTATO, 3));
        inventory.setStackInSlot(2, new ItemStack(Items.WHEAT_SEEDS, 3));
        reactor.getEnergyStorage().receiveEnergy(50000, false);
        ((SidedFluidTankComponent<?>) field(reactor, "water")).fillForced(new FluidStack(Fluids.WATER, 3000), FluidAction.EXECUTE);
        for (int index = 0; index < 3; index++) reactor.work();
        var tank = ((BiofuelAccess) reactor).auram$biofuel();
        check(tank.getFluidAmount() == 1167, "mixed fuel " + tank.getFluidAmount());
        buy(perk, 1);
        var drill = (ItemInfinityDrill) item("infinity_drill").getItem();
        var tool = drill.createStack(0, 0, false);
        drill.setCanCharge(tool, true);
        hands(new ItemStack(Items.BUCKET), tool);
        tap(pos);
        check(tank.getFluidAmount() == 167, "drain");
        tap(pos);
        check(ItemInfinity.getPowerFromStack(tool) > 0, "tool power");
        buy(perk, 2);
        tank.fillForced(new FluidStack(ModuleCore.BIOFUEL.getSourceFluid().get(), 1000), FluidAction.EXECUTE);
        hands(new ItemStack(Items.BUCKET), ItemStack.EMPTY);
        tap(pos);
        var unit = (LatexProcessingUnitTile) machine(pos.east(), "latex_processing_unit");
        tap(pos.east());
        check(unit.getEnergyStorage().getEnergyStored() > 0, "machine power");
        buy(perk, 3);
        player.level().setBlock(pos.west(), Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        hands(new ItemStack(Items.BUCKET), ItemStack.EMPTY);
        for (var crop : List.of(Items.WATER_BUCKET, Items.WHEAT, Items.POTATO, Items.CARROT)) player.getInventory().add(new ItemStack(crop));
        check(tap(pos.west()).contains("15,560"), "workshop");
        done(perk);
    }

    private static int deliveryTick;

    private static void dispatch() {
        var pos = base.south(8);
        var level = player.serverLevel();
        var tile = (TransporterTile) machine(pos, "transporter");
        level.setBlock(pos.east(), Blocks.BARREL.defaultBlockState(), 3);
        level.setBlock(pos.west(), Blocks.BARREL.defaultBlockState(), 3);
        var box = new ItemStack(Items.SHULKER_BOX);
        var cargo = NonNullList.withSize(27, ItemStack.EMPTY);
        cargo.set(0, new ItemStack(Items.DIAMOND, 3));
        box.addTagElement("BlockEntityTag", ContainerHelper.saveAllItems(new CompoundTag(), cargo));
        ((BarrelBlockEntity) level.getBlockEntity(pos.west())).setItem(0, box);
        var factory = ModuleTransportStorage.ITEM_TRANSPORTER;
        tile.getTransporterTypeMap().put(Direction.WEST, factory.create(tile, Direction.WEST, TransporterAction.EXTRACT));
        tile.getTransporterTypeMap().put(Direction.EAST, factory.create(tile, Direction.EAST, TransporterAction.INSERT));
    }

    private static void house() {
        var perk = id("freight_batching");
        var pos = base.south(8);
        var level = player.serverLevel();
        var home = (BarrelBlockEntity) level.getBlockEntity(pos.east());
        var source = (BarrelBlockEntity) level.getBlockEntity(pos.west());
        check(home.getItem(0).is(Items.SHULKER_BOX) && source.isEmpty(), "delivered");
        buy(perk, 1);
        hands(new ItemStack(Items.FEATHER), ItemStack.EMPTY);
        tap(pos);
        tap(pos.west());
        check(home.isEmpty(), "call");
        buy(perk, 2);
        int slot = java.util.stream.IntStream.range(0, 36).filter(index -> player.getInventory().getItem(index).is(Items.SHULKER_BOX)).findFirst().orElseThrow();
        hands(player.getInventory().removeItemNoUpdate(slot), ItemStack.EMPTY);
        tap(pos.west());
        check(!home.isEmpty(), "sent back");
        buy(perk, 3);
        hands(ItemStack.EMPTY, new ItemStack(Items.FEATHER));
        var site = pos.south(2);
        var snapshot = BlockSnapshot.create(level.dimension(), level, site);
        level.setBlock(site, Blocks.SHULKER_BOX.defaultBlockState(), 3);
        ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP);
        HouseCall.tick(player);
        check(((ShulkerBoxBlockEntity) level.getBlockEntity(site)).getItem(0).getCount() == 3
                && !BlockItem.getBlockEntityData(home.getItem(0)).contains("Items"), "swap once");
        done(perk);
    }

    private static void tunnel() {
        var perk = id("charge_recovery");
        var pos = base.east(8);
        var level = player.serverLevel();
        var drill = (ItemInfinityDrill) item("infinity_drill").getItem();
        var stack = drill.createStack(0, 500, false);
        hands(stack, ItemStack.EMPTY);
        player.teleportTo(pos.getX() + 0.5, pos.getY() - 1, pos.getZ() - 1.5);
        player.setXRot(player.xRotO = 0);
        player.setYRot(player.yRotO = 0);
        level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        drill.mineBlock(stack, level, level.getBlockState(pos), pos, player);
        check(level.isEmptyBlock(pos), "paid mining");
        buy(perk, 1);
        hands(stack, new ItemStack(Items.TORCH));
        level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos.east(), Blocks.WATER.defaultBlockState(), 3);
        tap(pos);
        var mode = player.gameMode.getGameModeForPlayer();
        check(ForgeHooks.onBlockBreakEvent(level, mode, player, pos) < 0, "fluid stop");
        enabled(perk, false);
        check(ForgeHooks.onBlockBreakEvent(level, mode, player, pos) >= 0, "disabled");
        enabled(perk, true);
        buy(perk, 2);
        hands(stack, new ItemStack(Items.COBBLESTONE, 16));
        TunnelStride.tick(player);
        check(level.getBlockState(player.blockPosition().below()).is(Blocks.COBBLESTONE) && player.getOffhandItem().getCount() == 15, "floor");
        buy(perk, 3);
        level.setBlock(pos.south().above(), Blocks.STONE.defaultBlockState(), 3);
        int fuel = drill.getFuelFromStack(stack);
        tap(pos);
        check(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.south().above()) && level.getBlockState(pos.east()).is(Blocks.COBBLESTONE)
                && drill.getFuelFromStack(stack) < fuel, "sealed stairs");
        done(perk);
    }

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("T07 gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
        check(result.status() == LearnResult.Status.CANCELLED && profile.skill(SKILL).knowledge() == knowledge, "unearned " + perk);
    }

    private static void buy(Id perk, int rank) {
        var profile = AuramAdapt.profile(player);
        long knowledge = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var purchase = profile.learn(perk, rank, LearnOptions.paying());
        check(purchase.succeeded() && purchase.toLevel() == rank, perk + " " + rank + ": " + purchase.status());
        check(profile.skill(SKILL).knowledge() == knowledge - (rank == 3 ? 4 : 3)
                && profile.power() == power + (rank == 1 ? 1 : 0), "cost of " + perk);
    }

    private static void enabled(Id perk, boolean enabled) {
        check(AuramAdapt.profile(player).preferences().set(perk, "enabled", enabled ? "ON" : "OFF"), "toggle " + perk);
    }

    private static String tap(BlockPos pos) {
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5);
        messages.clear();
        var event = new LeftClickBlock(player, pos, Direction.UP, LeftClickBlock.Action.START);
        MinecraftForge.EVENT_BUS.post(event);
        LogUtils.getLogger().info("T07 tap {}: {}", pos, messages);
        check(event.isCanceled(), "unhandled " + pos + " at " + player.position());
        return String.join("\n", messages);
    }

    private static void hands(ItemStack main, ItemStack off) {
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, main);
        player.setItemInHand(InteractionHand.OFF_HAND, off);
    }

    private static void check(boolean valid, String reason) {
        if (!valid) throw new AssertionError(reason);
    }
}
