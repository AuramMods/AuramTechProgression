package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.engine.player.EnginePlayerProfile;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.weather.OverworldWeather;
import art.arcane.auramprogression.AuramProgression;
import com.enderio.enderio.api.EnderIORegistries;
import com.enderio.enderio.api.conduits.Conduit;
import com.enderio.enderio.api.conduits.connection.ConnectionStatus;
import com.enderio.enderio.api.io.RedstoneControl;
import com.enderio.enderio.api.soul.Soul;
import com.enderio.enderio.api.soul.SoulBoundUtils;
import com.enderio.enderio.content.conduits.bundle.ConduitBundleBlockEntity;
import com.enderio.enderio.content.conduits.type.item.ItemConduitConnectionConfig;
import com.enderio.enderio.content.conduits.type.item.ItemConduitTicker;
import com.enderio.enderio.content.machines.alloy.AlloySmelterBlockEntity;
import com.enderio.enderio.content.machines.obelisks.weather.WeatherObeliskBlockEntity;
import com.enderio.enderio.content.machines.sag_mill.SagMillBlockEntity;
import com.enderio.enderio.content.machines.soul_binder.SoulBinderBlockEntity;
import com.enderio.enderio.content.machines.stirling_generator.StirlingGeneratorBlockEntity;
import com.enderio.enderio.content.machines.vat.VatBlockEntity;
import com.enderio.enderio.content.tools.vials.SoulVialItem;
import com.enderio.enderio.foundation.block.entity.MachineBlockEntity;
import com.enderio.enderio.foundation.block.entity.PoweredMachineBlockEntity;
import com.enderio.enderio.init.EIOConduits;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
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
public final class EnderFixture {
    private static final Id SKILL = Id.parse("auram:enderneering");
    private static final List<String> messages = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static BlockPos base;
    private static int ticks;

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testEnder") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testEnder") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Ender");
                    visitor = join(server, "Neighbor");
                    base = new BlockPos(3, 165, 6);
                }
                case 35 -> {
                    for (var actor : List.of(player, visitor)) {
                        var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
                        AuramSkills.assign(actor, EnderProgress.SKILL);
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
            LogUtils.getLogger().error("T04 FAIL at tick " + ticks, error);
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

    private static final Id START = slot("furnace_draft");
    private static final Id LOCK = slot("crucible_control");
    private static final Id LENS = slot("balanced_rotor");
    private static final Id CAN = slot("culture_clock");
    private static final Id SHOT = slot("soul_impedance");
    private static final Id FRONT = slot("storm_timing");

    private static Id slot(String name) { return Id.of("auram", "enderneering/" + name); }

    private static ItemStack item(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.get(EnderProgress.id(path)));
    }

    private static FluidStack fluid(String name, int amount) {
        return new FluidStack(BuiltInRegistries.FLUID.get(EnderProgress.id("fluid_" + name + "_still")), amount);
    }

    private static BlockEntity place(BlockPos pos, String name) {
        var level = player.serverLevel();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(EnderProgress.id(name)).defaultBlockState());
        var target = level.getBlockEntity(pos);
        if (target instanceof MachineBlockEntity machine) machine.setMachineOwner(player.getUUID());
        if (target instanceof PoweredMachineBlockEntity powered) {
            powered.getInventory().setStackInSlot(powered.getCapacitorSlotIndex(), item("octadic_capacitor"));
        }
        return target;
    }

    private static void drive(PoweredMachineBlockEntity machine, int count) {
        for (int step = 0; step < count; step++) {
            machine.getEnergyStorage().addEnergy(5000);
            machine.serverTick();
        }
    }

    private static void setUp() {
        player.teleportTo(3, 165, 6);
        player.setNoGravity(true);
        for (var perk : List.of(START, LOCK, LENS, CAN, SHOT, FRONT)) {
            denied(player, perk);
            denied(visitor, perk);
        }
        var stirling = (StirlingGeneratorBlockEntity) place(base, "stirling_generator");
        StirlingGeneratorBlockEntity.FUEL.setStackInSlot(stirling, new ItemStack(Items.COAL));
        stirling.serverTick();
        check(EnderProgress.has(player, "generation"), "Stirling fuel");
        var mill = (SagMillBlockEntity) place(base.south(4), "sag_mill");
        SagMillBlockEntity.INPUT.setStackInSlot(mill, new ItemStack(Items.IRON_ORE));
        drive(mill, 210);
        check(EnderProgress.has(player, "ore"), "SAG ore " + SagMillBlockEntity.OUTPUT.getItemStacks(mill.getInventory()));
        var smelter = (AlloySmelterBlockEntity) place(base.south(7), "alloy_smelter");
        AlloySmelterBlockEntity.INPUTS.get(0).setStackInSlot(smelter, new ItemStack(Items.IRON_INGOT));
        AlloySmelterBlockEntity.INPUTS.get(1).setStackInSlot(smelter, new ItemStack(Items.COPPER_INGOT));
        drive(smelter, 400);
        check(EnderProgress.has(player, "alloy"), "Smelted alloy " + AlloySmelterBlockEntity.OUTPUT.getItemStack(smelter));
        var vat = (VatBlockEntity) place(base.east(6), "vat");
        vat.getInputTank().setFluid(new FluidStack(Fluids.WATER, 5000));
        VatBlockEntity.REAGENTS.get(0).setStackInSlot(vat, new ItemStack(Items.WHEAT_SEEDS, 8));
        VatBlockEntity.REAGENTS.get(1).setStackInSlot(vat, new ItemStack(Items.POTATO, 8));
        for (int step = 0; step < 1400; step++) vat.serverTick();
        check(EnderProgress.has(player, "operation/vat"), "VAT " + vat.getOutputTank().getFluidAmount());
        var binder = (SoulBinderBlockEntity) place(base.east(6).south(4), "soul_binder");
        binder.getFluidTank().setFluid(fluid("xp_juice", 10000));
        SoulBinderBlockEntity.INPUT_SOUL.setStackInSlot(binder, SoulVialItem.forSoul(Soul.of(EntityType.ENDERMAN)));
        SoulBinderBlockEntity.INPUT_OTHER.setStackInSlot(binder, item("vibrant_crystal"));
        drive(binder, 3000);
        check(EnderProgress.has(player, "operation/soul_binder"), "Bound Enderman " + binder.getCraftingProgress() + " " + binder.getFluidTank().getFluid());
        var obelisk = (WeatherObeliskBlockEntity) place(base.east(6).south(7), "weather_obelisk");
        launch(obelisk, player.level().isRaining() ? "liquid_sunshine" : "cloud_seed");
        check(EnderProgress.has(player, "operation/weather_obelisk"), "Weather change");
        LogUtils.getLogger().info("T04 PASS native jobs: Stirling, SAG, alloy, VAT, Soul Binder, weather");
    }

    private static void launch(WeatherObeliskBlockEntity obelisk, String name) {
        obelisk.getTank().setFluid(fluid(name, 1000));
        WeatherObeliskBlockEntity.ROCKET.setStackInSlot(obelisk, new ItemStack(Items.FIREWORK_ROCKET));
        for (int step = 0; step < 605; step++) obelisk.serverTick();
        check(obelisk.getTank().isEmpty() && WeatherObeliskBlockEntity.ROCKET.getItemStack(obelisk).isEmpty(), "launch " + name);
    }

    private static ConduitBundleBlockEntity conduit(BlockPos pos, ResourceKey<Conduit<?, ?>> key) {
        var bundle = (ConduitBundleBlockEntity) place(pos, "conduit");
        var holder = player.level().registryAccess().registryOrThrow(EnderIORegistries.Keys.CONDUIT).getHolderOrThrow(key);
        var result = bundle.addConduit(holder, null, player);
        check(bundle.getConduits().contains(holder), "conduit placement " + result);
        return bundle;
    }

    private static void off(Id perk) {
        check(AuramAdapt.profile(player).unlearn(perk, 0, LearnOptions.paying()).succeeded(), "unlearn " + perk);
    }

    private static void power() {
        var generator = (StirlingGeneratorBlockEntity) player.level().getBlockEntity(base);
        var left = (SagMillBlockEntity) place(base.east(2), "sag_mill");
        var right = (SagMillBlockEntity) place(base.east().north(), "sag_mill");
        var bundle = conduit(base.east(), EIOConduits.ENERGY);
        var line = bundle.getConduits().get(0);
        for (var side : List.of(Direction.WEST, Direction.EAST, Direction.NORTH)) {
            bundle.setConnectionStatus(line, side, ConnectionStatus.CONNECTED_BLOCK);
        }
        var storage = generator.getEnergyStorage();
        storage.setEnergyStored(6000);
        buy(START, 1);
        hands(new ItemStack(Items.REDSTONE), ItemStack.EMPTY);
        tap(base);
        check(storage.getEnergyStored() == 4000 && left.getEnergyStorage().getEnergyStored() + right.getEnergyStorage().getEnergyStored() == 2000, "one branch");
        buy(START, 2);
        hands(new ItemStack(Items.REDSTONE), new ItemStack(Items.REDSTONE_TORCH));
        tap(base);
        check(storage.extractEnergy(5000, false) == 0 && storage.getEnergyStored() == 2000, "charge reserve");
        enabled(START, false);
        check(storage.extractEnergy(5000, true) == 2000, "off charge reserve");
        enabled(START, true);
        buy(START, 3);
        tap(base);
        left.getEnergyStorage().setEnergyStored(0);
        right.getEnergyStorage().setEnergyStored(0);
        storage.setEnergyStored(6000);
        tap(base);
        check(storage.getEnergyStored() == 4000, "only one restart");
        BlackStart.tick(player);
        check(storage.getEnergyStored() == 2000 && left.getEnergyStorage().getEnergyStored() == 2000
                && right.getEnergyStorage().getEnergyStored() == 2000, "two restarts");
        off(START);
    }

    private static ChestBlockEntity chest(BlockPos pos) {
        player.level().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        return (ChestBlockEntity) player.level().getBlockEntity(pos);
    }

    private static void lens() {
        var pos = base.south(4);
        var chest = chest(pos.east(2));
        var bundle = conduit(pos.east(), EIOConduits.ITEM);
        var line = bundle.getConduits().get(0);
        var source = ItemConduitConnectionConfig.DEFAULT.withIsExtract(true).withExtractRedstoneControl(RedstoneControl.ALWAYS_ACTIVE);
        var target = ItemConduitConnectionConfig.DEFAULT.withIsInsert(true).withIsExtract(false).withInsertChannel(DyeColor.BLUE);
        bundle.setConnectionConfig(line, Direction.WEST, source);
        bundle.setConnectionConfig(line, Direction.EAST, target);
        buy(LENS, 1);
        hands(item("conduit_probe"), new ItemStack(Items.RAW_IRON));
        check(tap(pos).contains("Route at"), "route");
        buy(LENS, 2);
        check(tap(pos).contains("Colors"), "color");
        buy(LENS, 3);
        hands(item("conduit_probe"), item("yeta_wrench"));
        tap(pos);
        check(((ItemConduitConnectionConfig) bundle.getConnectionConfig(line, Direction.EAST)).insertChannel() == source.extractChannel(), "repair");
        hands(item("conduit_probe"), ItemStack.EMPTY);
        check(tap(pos).contains("open"), "open");
        for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(Items.BRICK, 64));
        check(tap(pos).contains("Full"), "full storage");
        off(LENS);
    }

    private static void alloys() {
        var pos = base.south(7);
        var first = (AlloySmelterBlockEntity) player.level().getBlockEntity(pos);
        var second = (AlloySmelterBlockEntity) place(pos.east().north(), "alloy_smelter");
        var source = chest(pos.east(2));
        AlloySmelterBlockEntity.OUTPUT.setStackInSlot(first, ItemStack.EMPTY);
        var bundle = conduit(pos.east(), EIOConduits.ITEM);
        var line = bundle.getConduits().get(0);
        var output = ItemConduitConnectionConfig.DEFAULT.withIsInsert(false).withIsExtract(true).withExtractRedstoneControl(RedstoneControl.ALWAYS_ACTIVE);
        var input = ItemConduitConnectionConfig.DEFAULT.withIsInsert(true).withIsExtract(false);
        bundle.setConnectionConfig(line, Direction.EAST, output);
        bundle.setConnectionConfig(line, Direction.WEST, input);
        bundle.setConnectionConfig(line, Direction.NORTH, input.withIsInsert(false));
        var network = bundle.getConduitNode(line).getNetwork();
        Runnable transfer = () -> {
            network.ensureCachesReady();
            ItemConduitTicker.INSTANCE.tick(player.serverLevel(), network, 20 - (int) (player.level().getGameTime() % 20));
        };
        buy(LOCK, 1);
        var slot = AlloySmelterBlockEntity.INPUTS.get(0);
        slot.setStackInSlot(first, new ItemStack(Items.REDSTONE));
        hands(item("conductive_alloy_ingot"), ItemStack.EMPTY);
        check(tap(pos).contains("Redstone"), "diagnostic");
        slot.setStackInSlot(first, ItemStack.EMPTY);
        buy(LOCK, 2);
        source.setItem(0, new ItemStack(Items.REDSTONE));
        transfer.run();
        check(slot.getItemStack(first).is(Items.REDSTONE) && source.isEmpty(), "delivery " + network.allChannels() + slot.getItemStack(first));
        hands(item("conductive_alloy_ingot"), item("conduit_probe"));
        check(tap(pos).contains("Returned") && slot.getItemStack(first).isEmpty() && source.getItem(0).is(Items.REDSTONE), "return");
        buy(LOCK, 3);
        hands(item("conductive_alloy_ingot"), new ItemStack(Items.HOPPER));
        tap(pos);
        hands(item("redstone_alloy_ingot"), new ItemStack(Items.HOPPER));
        tap(second.getBlockPos());
        bundle.setConnectionConfig(line, Direction.NORTH, input);
        source.setItem(1, new ItemStack(Items.IRON_INGOT));
        transfer.run();
        transfer.run();
        check(slot.getItemStack(first).is(Items.IRON_INGOT) && slot.getItemStack(second).is(Items.REDSTONE) && source.isEmpty(),
                "sorting " + slot.getItemStack(first) + slot.getItemStack(second));
        off(LOCK);
    }

    private static void cans() {
        var pos = base.east(6);
        var vat = (VatBlockEntity) player.level().getBlockEntity(pos);
        var tank = place(pos.east(2), "fluid_tank").getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        buy(CAN, 1);
        int amount = vat.getOutputTank().getFluidAmount();
        hands(new ItemStack(Items.BUCKET), ItemStack.EMPTY);
        tap(pos);
        check(vat.getOutputTank().getFluidAmount() == amount - 1000 && FluidUtil.getFluidContained(player.getMainHandItem()).isPresent(), "filled can");
        buy(CAN, 2);
        tap(pos.east(2));
        check(tank.getFluidInTank(0).getAmount() == 1000 && player.getMainHandItem().is(Items.BUCKET), "empty can");
        buy(CAN, 3);
        hands(item("hootch_bucket"), new ItemStack(Items.HOPPER));
        tap(pos.east(2));
        FieldDistillery.tick(player);
        check(tank.getFluidInTank(0).getAmount() == 1000 && player.getMainHandItem().isEmpty(), "reserve waited");
        tank.drain(1000, FluidAction.EXECUTE);
        FieldDistillery.tick(player);
        check(tank.getFluidInTank(0).getAmount() == 1000, "reserve activated");
        off(CAN);
    }

    private static void shots() {
        var pos = base.north(3);
        var level = player.serverLevel();
        player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        player.setYRot(-90);
        player.setXRot(0);
        for (int rank = 1; rank <= 3; rank++) {
            buy(SHOT, rank);
            var pig = EntityType.PIG.create(level);
            if (rank < 3) {
                pig.setPos(player.getEyePosition().add(4, -.45, 0));
                pig.setNoGravity(true);
                level.addFreshEntity(pig);
                hands(item("soul_vial"), new ItemStack(Items.BOW));
            } else level.setBlockAndUpdate(pos.east(5).above(), Blocks.STONE.defaultBlockState());
            var event = new RightClickItem(player, InteractionHand.MAIN_HAND);
            MinecraftForge.EVENT_BUS.post(event);
            check(event.isCanceled() && player.getMainHandItem().isEmpty(), "thrown " + rank);
            var vial = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), entity -> entity.getItem().getItem() instanceof SoulVialItem).get(0);
            for (int step = 0; step < 5 && vial.isAlive(); step++) {
                LongShot.tick(player);
                if (vial.isAlive()) vial.tick();
            }
            if (rank == 1) {
                check(pig.isRemoved() && SoulBoundUtils.isBound(vial.getItem()), "ranged catch");
                vial.discard();
            } else if (rank == 2) check(pig.isRemoved() && SoulBoundUtils.isBound(player.getMainHandItem()), "returned vial");
            else check(!SoulBoundUtils.isBound(vial.getItem()) && level.getEntitiesOfClass(pig.getClass(), new AABB(pos.east(4).above())).size() == 1,
                    "release " + vial.position() + " " + vial.getItem().getTag() + " pigs " + level.getEntitiesOfClass(pig.getClass(), new AABB(pos).inflate(8)));
        }
        off(SHOT);
    }

    private static Object read(Object record, String component) throws ReflectiveOperationException {
        var getter = record.getClass().getDeclaredMethod(component);
        getter.setAccessible(true);
        return getter.invoke(record);
    }

    private static void weather() {
        var pos = base.east(6).south(7);
        var obelisk = (WeatherObeliskBlockEntity) player.level().getBlockEntity(pos);
        var world = player.serverLevel().getLevelData();
        boolean raining = world.isRaining();
        for (int rank = 1; rank <= 3; rank++) {
            buy(FRONT, rank);
            if (rank > 1) {
                hands(new ItemStack(rank == 2 ? Items.CLOCK : Items.FEATHER), new ItemStack(Items.FIREWORK_ROCKET));
                tap(base.east(16));
            }
            hands(new ItemStack(Items.FIREWORK_ROCKET), ItemStack.EMPTY);
            tap(pos);
            check(ObeliskFront.local(obelisk), "local " + rank);
            launch(obelisk, rank == 2 ? "liquid_sunshine" : "cloud_seed");
            check(!ObeliskFront.local(obelisk) && raining == world.isRaining(), "local launch " + rank);
            try {
                var active = OverworldWeather.class.getDeclaredField("active");
                active.setAccessible(true);
                var anomalies = (List<?>) read(active.get(null), "anomalies");
                var front = read(anomalies.get(anomalies.size() - 1), "anomaly");
                check((int) read(front, "x") == (rank == 1 ? 0 : 1) && (int) read(front, "radius") == (rank == 1 ? 3 : 1)
                        && (long) read(front, "expiresAt") == player.level().getGameTime() + 6000
                        && (float) read(front, "humidity") == (rank == 2 ? -1 : 1) && (float) read(front, "pressure") == (rank == 2 ? 1 : -1)
                        && ((float) read(front, "windX") > 0) == (rank == 3), front.toString());
                LogUtils.getLogger().info("T04 field {}", front);
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError(failure);
            }
        }
        off(FRONT);
    }

    private static void run(MinecraftServer server) {
        int failed = 0;
        for (Runnable test : List.<Runnable>of(EnderFixture::power, EnderFixture::alloys, EnderFixture::lens, EnderFixture::cans,
                EnderFixture::shots, EnderFixture::weather)) {
            try {
                test.run();
            } catch (Throwable failure) {
                LogUtils.getLogger().error("T04 component failed", failure);
                failed++;
                for (var key : List.copyOf(AuramAdapt.profile(player).skill(SKILL).adaptations().keySet())) off(key);
            }
        }
        check(failed == 0, "failed components: " + failed);
        for (var perk : List.of(START, LOCK, LENS, CAN, SHOT, FRONT)) denied(visitor, perk);
        LogUtils.getLogger().info("T04 PASS 18 ranks, native machines, conduits, vials and local weather");
        server.halt(false);
    }

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("T04 gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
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
        LogUtils.getLogger().info("T04 tap {}: {}", pos, messages);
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
