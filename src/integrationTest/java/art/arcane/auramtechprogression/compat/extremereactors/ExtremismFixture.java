package art.arcane.auramtechprogression.compat.extremereactors;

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
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import it.zerono.mods.extremereactors.gamecontent.multiblock.common.FluidType;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import it.zerono.mods.extremereactors.api.reactor.ReactantType;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.MultiblockReactor;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reactor.part.ReactorSolidAccessPortEntity;
import it.zerono.mods.extremereactors.gamecontent.multiblock.fluidizer.MultiblockFluidizer;
import it.zerono.mods.extremereactors.gamecontent.multiblock.turbine.MultiblockTurbine;
import it.zerono.mods.extremereactors.gamecontent.multiblock.reprocessor.MultiblockReprocessor;
import it.zerono.mods.zerocore.lib.data.IoDirection;
import it.zerono.mods.zerocore.lib.data.WideAmount;
import it.zerono.mods.zerocore.lib.data.stack.OperationMode;
import it.zerono.mods.zerocore.lib.energy.EnergySystem;
import it.zerono.mods.zerocore.lib.multiblock.IMultiblockPart;
import it.zerono.mods.zerocore.lib.multiblock.AbstractMultiblockController;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class ExtremismFixture {
    private static final Id SKILL = Id.parse("auram:extremism");
    private static final List<String> messages = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static BlockPos base;
    private static int ticks;

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testExtremism") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testExtremism") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Extremism");
                    visitor = join(server, "Neighbor");
                    base = new BlockPos(3, 165, 6);
                    player.teleportTo(3, 165, 4);
                    player.setNoGravity(true);
                }
                case 35 -> {
                    for (var actor : List.of(player, visitor)) {
                        var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
                        AuramSkills.assign(actor, ExtremismProgress.SKILL);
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
            LogUtils.getLogger().error("T05 FAIL at tick " + ticks, error);
            server.halt(false);
        }
    }

    private static ServerPlayer join(MinecraftServer server, String name) {
        var actor = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.randomUUID(), name));
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {
                if (actor == player && packet instanceof ClientboundSystemChatPacket chat) {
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

    private static final Id ALARM = Id.parse("auram:extremism/metered_fission");
    private static final Id GRID = Id.parse("auram:extremism/generator_winding");
    private static final Id SPIN = Id.parse("auram:extremism/induction_trim");
    private static final Id CYCLE = Id.parse("auram:extremism/recovery_circuit");
    private static final Id RESERVE = Id.parse("auram:extremism/mixer_calibration");

    private static void block(BlockPos pos, String path) {
        var block = BuiltInRegistries.BLOCK.get(ExtremismProgress.id(path));
        check(block != Blocks.AIR, path);
        player.level().setBlockAndUpdate(pos, block.defaultBlockState());
        if (path.endsWith("controller")) ExtremismProgress.bind(player, player.level().getBlockEntity(pos));
    }

    private static ItemStack stack(String path, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ExtremismProgress.id(path)), count);
    }

    private static void shell(BlockPos center, int radius, int height, String name) {
        for (int east = -radius; east <= radius; east++) for (int south = -radius; south <= radius; south++) {
            for (int up = 0; up < height; up++) {
                if (up == 0 || up == height - 1 || Math.abs(east) == radius || Math.abs(south) == radius)
                    block(center.offset(east, up, south), name + "casing");
            }
        }
        block(center.north(radius).above(), name + "controller");
    }

    private static void reactor(BlockPos center) {
        shell(center, 1, 3, "reinforced_reactor");
        block(center.above(), "reinforced_reactorfuelrod");
        block(center.above(2), "reinforced_reactorcontrolrod");
        block(center.south().above(), "reinforced_reactorsolidaccessport");
        block(center.east().above(), "reinforced_reactorpowertapfe_active");
        block(center.west().above(), "reinforced_reactorpowertapfe_active");
    }

    private static void turbine(BlockPos center) {
        shell(center, 2, 4, "basic_turbine");
        block(center.above(3), "basic_turbinerotorbearing");
        block(center.south(2).above(), "basic_turbinefluidport_forge_passive");
        block(center.east(2).above(), "basic_turbinepowertapfe_active");
        block(center.above(), "basic_turbinerotorshaft");
        block(center.above(2), "basic_turbinerotorshaft");
        for (var direction : Direction.Plane.HORIZONTAL) {
            block(center.above(2).relative(direction), "basic_turbinerotorblade");
            block(center.above().relative(direction), "minecraft:iron_block");
        }
    }

    private static void setUp() {
        for (var id : List.of(ALARM, GRID, SPIN, CYCLE, RESERVE)) denied(player, id);
        reactor(base);
        reactor(base.east(6));
        block(base.east(2).above(), "enderio:sag_mill");
        block(base.west(2).above(), "enderio:sag_mill");
        turbine(base.south(7));
        turbine(base.south(7).east(6));
        var mix = base.east(12);
        shell(mix, 1, 3, "fluidizer");
        block(mix.above(2), "fluidizersolidinjector");
        block(mix.south().above(), "fluidizersolidinjector");
        block(mix.east().above(), "fluidizeroutputport");
        block(mix.west().above(), "fluidizerpowerport");
        var cycle = base.east(12).south(6);
        shell(cycle, 1, 7, "reprocessor");
        block(cycle, "reprocessorcollector");
        block(cycle.above(6), "reprocessorwasteinjector");
        block(cycle.south().above(), "reprocessorfluidinjector");
        block(cycle.east().above(), "reprocessoroutputport");
        block(cycle.west().above(), "reprocessorpowerport");
    }

    private static AbstractMultiblockController<?> machine(BlockPos center) {
        var controller = (AbstractMultiblockController<?>) ((IMultiblockPart<?>) player.level().getBlockEntity(center)).getMultiblockController().orElseThrow();
        check(controller.isAssembled(), controller.getClass().getSimpleName() + " " + controller.getLastError().map(error -> error.getChatMessage().getString() + error.getPosition()));
        check(ExtremismProgress.operator(controller) == player, "owner " + center);
        return controller;
    }

    private static void run(MinecraftServer server) {
        if (ticks < 55) return;
        var reactor = (MultiblockReactor) machine(base);
        var turbine = (MultiblockTurbine) machine(base.south(7));
        var processor = (MultiblockReprocessor) machine(base.east(12).south(6));
        var mixer = (MultiblockFluidizer) machine(base.east(12));
        if (ticks == 55) {
            var port = (ReactorSolidAccessPortEntity) player.level().getBlockEntity(base.south().above());
            port.getItemStackHandler(ReactantType.Fuel).setStackInSlot(0, stack("yellorium_ingot", 3));
            reactor.setMachineActive(true);
            turbine.setMachineActive(true);
            turbine.setInductorEngaged(true);
            processor.getFluidHandler().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            processor.getItemHandler(IoDirection.Input).setStackInSlot(0, stack("cyanite_ingot", 2));
            processor.setMachineActive(true);
            mixer.getSolidInjectors().get(0).getItemHandler().setStackInSlot(0, stack("yellorium_ingot", 2));
            mixer.getSolidInjectors().get(1).getItemHandler().setStackInSlot(0, stack("blutonium_ingot", 1));
            mixer.setMachineActive(true);
        }
        if (ticks > 355) {
            spin(server, turbine, reactor, processor, mixer);
            return;
        }
        processor.getEnergyStorage().insertEnergy(EnergySystem.ForgeEnergy, 1000, false);
        mixer.getEnergyStorage().insertEnergy(EnergySystem.ForgeEnergy, WideAmount.asImmutable(1000), OperationMode.Execute);
        turbine.getGasHandler().orElseThrow().fill(new FluidStack(BuiltInRegistries.FLUID.get(ExtremismProgress.id("steam")), 60), FluidAction.EXECUTE);
        if (ticks % 100 == 0) LogUtils.getLogger().info("T05 fuel {} heat {} FE {} rotor {} output {} mix {}", reactor.getFuelAmount(), reactor.getFuelHeatValue().getAsDouble(), reactor.getEnergyStoredPercentage(), turbine.getRotorSpeed(), processor.getItemHandler(IoDirection.Output).getStackInSlot(0), mixer.getFluidHandler().getFluidInTank(0).getAmount());
        if (ticks < 355) return;
        for (var proof : List.of("reactor/burn", "reactor/passive", "reactor/reinforced_passive", "turbine/steam", "turbine/power", "reprocessor/blutonium_ingot", "fluidizer/mixing")) check(ExtremismProgress.has(player, proof), proof);
        for (var id : List.of(ALARM, GRID, SPIN, CYCLE, RESERVE)) denied(visitor, id);
        LogUtils.getLogger().info("T05 PASS native receipts");
        buy(SPIN, 1);
        hands(new ItemStack(Items.CLOCK), ItemStack.EMPTY);
        tap(base.south(7));
        turbine.getFluidContainer().extract(FluidType.Gas, 10000, OperationMode.Execute);
    }

    private static long energy;
    private static float speed;

    private static void spin(MinecraftServer server, MultiblockTurbine turbine, MultiblockReactor reactor, MultiblockReprocessor processor, MultiblockFluidizer mixer) {
        var system = EnergySystem.ForgeEnergy;
        if (ticks == 356) {
            check(turbine.getEnergyGeneratedLastTick() == 0 && turbine.getRotorSpeed() > 0, "coast");
            speed = turbine.getRotorSpeed();
            energy = turbine.getEnergyStored(system).getIntegerPart();
            buy(SPIN, 2);
            hands(new ItemStack(Items.REDSTONE), ItemStack.EMPTY);
            tap(base.south(7));
            return;
        }
        check(turbine.getEnergyStored(system).getIntegerPart() > energy && turbine.getRotorSpeed() < speed && messages.toString().contains("Rotor delivered"), "spin trade " + messages);
        buy(SPIN, 3);
        var other = (MultiblockTurbine) machine(base.south(7).east(6));
        other.setMachineActive(true);
        hands(new ItemStack(Items.BUCKET), ItemStack.EMPTY);
        tap(base.south(7));
        tap(base.south(7).east(6));
        turbine.getGasHandler().orElseThrow().fill(new FluidStack(BuiltInRegistries.FLUID.get(ExtremismProgress.id("steam")), 600), FluidAction.EXECUTE);
        Freewheel.tick(player);
        check(turbine.getVaporAmount() == 300 && other.getVaporAmount() == 300, "steam balance");
        release(SPIN);
        buy(ALARM, 1);
        hands(new ItemStack(Items.CLOCK), ItemStack.EMPTY);
        check(tap(base).contains("Fuel: " + reactor.getFuelAmount()), "read");
        reactor.getFuelHeat().set(705);
        buy(ALARM, 2);
        hands(new ItemStack(Items.CLOCK), new ItemStack(Items.BELL));
        check(tap(base).contains("rising"), "trend");
        reactor.getFuelHeat().set(801);
        player.tickCount += 20 - player.tickCount % 20;
        PlantControls.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        check(messages.toString().contains("fuel reached 800"), "heat alarm " + messages);
        buy(ALARM, 3);
        hands(new ItemStack(Items.BELL), ItemStack.EMPTY);
        MinecraftForge.EVENT_BUS.post(new RightClickItem(player, InteractionHand.MAIN_HAND));
        check(!reactor.isMachineActive() && reactor.getControlRodByIndex(0).orElseThrow().getInsertionRatio() == 100 && messages.toString().contains("1/1"), "rods");
        release(ALARM);
        coolant(mixer);
        cycle(processor);
        grid(reactor);
        LogUtils.getLogger().info("T05 PASS 15 paid ranks: coast, burst, 300/300 steam, alarm shutdown, real coolant, waste and FE transfers");
        server.halt(false);
    }

    private static void release(Id id) {
        check(AuramAdapt.profile(player).unlearn(id, 0, LearnOptions.paying()).succeeded(), "release " + id);
    }

    private static void coolant(MultiblockFluidizer mixer) {
        var pos = base.east(12);
        var output = mixer.getFluidHandler();
        var sample = output.getFluidInTank(0).copy();
        check(sample.getAmount() == 2000, "mixed");
        buy(RESERVE, 1);
        hands(new ItemStack(Items.BUCKET), new ItemStack(Items.ICE));
        tap(pos);
        check(output.drain(2000, FluidAction.SIMULATE).isEmpty() && output.drain(sample, FluidAction.EXECUTE).isEmpty(), "pipe lock");
        enabled(RESERVE, false);
        check(output.drain(2000, FluidAction.SIMULATE).getAmount() == 2000, "disabled");
        enabled(RESERVE, true);
        block(pos.east(3), "enderio:fluid_tank");
        block(pos.east(5), "enderio:fluid_tank");
        var leak = player.level().getBlockEntity(pos.east(3)).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        var good = player.level().getBlockEntity(pos.east(5)).getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        leak.fill(new FluidStack(sample, leak.getTankCapacity(0)), FluidAction.EXECUTE);
        buy(RESERVE, 2);
        tap(pos.east(3));
        CoolantReserve.tick(player);
        check(output.getFluidInTank(0).getAmount() == 2000, "full tank");
        buy(RESERVE, 3);
        tap(pos.east(5));
        leak.drain(leak.getTankCapacity(0), FluidAction.EXECUTE);
        CoolantReserve.tick(player);
        check(output.getFluidInTank(0).isEmpty() && leak.getFluidInTank(0).isEmpty() && good.getFluidInTank(0).getAmount() == 2000, "leak isolation " + messages);
        release(RESERVE);
    }

    private static void cycle(MultiblockReprocessor processor) {
        var pos = base.south().above();
        var port = (ReactorSolidAccessPortEntity) player.level().getBlockEntity(pos);
        port.setIoDirection(IoDirection.Output);
        var waste = port.getItemStackHandler(ReactantType.Waste);
        waste.setStackInSlot(0, stack("cyanite_ingot", 3));
        buy(CYCLE, 1);
        hands(stack("cyanite_ingot", 1), ItemStack.EMPTY);
        tap(pos);
        tap(base.east(12).south(6));
        FuelCycle.tick(player);
        var input = processor.getItemHandler(IoDirection.Input);
        check(waste.getStackInSlot(0).isEmpty() && input.getStackInSlot(0).getCount() == 3, "waste delivery");
        buy(CYCLE, 2);
        input.setStackInSlot(0, stack("cyanite_ingot", 64));
        waste.setStackInSlot(0, stack("cyanite_ingot", 2));
        block(pos.south(2), "minecraft:chest");
        tap(pos.south(2));
        FuelCycle.tick(player);
        check(waste.getStackInSlot(0).isEmpty() && ((net.minecraft.world.Container) player.level().getBlockEntity(pos.south(2))).getItem(0).getCount() == 2, "waste diversion");
        buy(CYCLE, 3);
        port.setIoDirection(IoDirection.Input);
        hands(stack("blutonium_ingot", 1), ItemStack.EMPTY);
        tap(pos);
        tap(pos.east(6));
        FuelCycle.tick(player);
        var other = (ReactorSolidAccessPortEntity) player.level().getBlockEntity(pos.east(6));
        check(other.getItemStackHandler(ReactantType.Fuel).getStackInSlot(0).getCount() == 1 && processor.getItemHandler(IoDirection.Output).getStackInSlot(0).isEmpty(), "fuel delivery");
        release(CYCLE);
    }

    private static void grid(MultiblockReactor reactor) {
        var system = EnergySystem.ForgeEnergy;
        for (var pos : List.of(base.east(2).above(), base.west(2).above())) {
            var mill = (com.enderio.enderio.content.machines.sag_mill.SagMillBlockEntity) player.level().getBlockEntity(pos);
            mill.getInventory().setStackInSlot(mill.getCapacitorSlotIndex(), stack("enderio:octadic_capacitor", 1));
            mill.serverTick();
        }
        it.zerono.mods.zerocore.lib.energy.WideEnergyBuffer buffer;
        try {
            var getter = it.zerono.mods.extremereactors.gamecontent.multiblock.common.AbstractEnergyGeneratorMultiblockController.class.getDeclaredMethod("getEnergyBuffer");
            getter.setAccessible(true);
            buffer = (it.zerono.mods.zerocore.lib.energy.WideEnergyBuffer) getter.invoke(reactor);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
        var critical = player.level().getBlockEntity(base.east(2).above()).getCapability(ForgeCapabilities.ENERGY, Direction.WEST).orElseThrow(IllegalStateException::new);
        var spare = player.level().getBlockEntity(base.west(2).above()).getCapability(ForgeCapabilities.ENERGY, Direction.EAST).orElseThrow(IllegalStateException::new);
        int initial = spare.getEnergyStored();
        int start = critical.getEnergyStored();
        buy(GRID, 1);
        hands(new ItemStack(Items.REDSTONE_TORCH), ItemStack.EMPTY);
        tap(base.east().above());
        buffer.setEnergyStored(WideAmount.asImmutable(100), system);
        reactor.performOutputCycle();
        LogUtils.getLogger().info("T05 grid {} {} -> {} {} buffer {}", start, initial, critical.getEnergyStored(), spare.getEnergyStored(), reactor.getEnergyStored(system));
        check(spare.getEnergyStored() == initial && critical.getEnergyStored() > start, "priority");
        buy(GRID, 2);
        hands(new ItemStack(Items.LEVER), ItemStack.EMPTY);
        tap(base.west().above());
        var mill = (com.enderio.enderio.content.machines.sag_mill.SagMillBlockEntity) player.level().getBlockEntity(base.east(2).above());
        mill.getEnergyStorage().setEnergyStored(critical.getMaxEnergyStored());
        buffer.setEnergyStored(WideAmount.asImmutable(100), system);
        reactor.performOutputCycle();
        check(spare.getEnergyStored() == initial, "shed");
        buy(GRID, 3);
        hands(new ItemStack(Items.REDSTONE), ItemStack.EMPTY);
        tap(base.west().above());
        buffer.setEnergyStored(reactor.getCapacity(system), system);
        reactor.performOutputCycle();
        check(spare.getEnergyStored() == initial, "wait");
        IslandGrid.tick(player);
        reactor.performOutputCycle();
        check(spare.getEnergyStored() > initial, "restore " + reactor.getEnergyStoredPercentage());
    }

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("T05 gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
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
        LogUtils.getLogger().info("T05 tap {}: {}", pos, messages);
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
