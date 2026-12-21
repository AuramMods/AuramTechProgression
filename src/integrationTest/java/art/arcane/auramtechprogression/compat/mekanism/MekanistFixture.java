package art.arcane.auramtechprogression.compat.mekanism;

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
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.gas.GasStack;
import mekanism.api.chemical.infuse.InfusionStack;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.content.miner.MinerItemStackFilter;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismGases;
import mekanism.common.registries.MekanismInfuseTypes;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityMetallurgicInfuserFactory;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import mekanism.common.tile.machine.TileEntityElectrolyticSeparator;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import mekanism.common.tile.transmitter.TileEntityPressurizedTube;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class MekanistFixture {
    private static final Id SKILL = Id.parse("auram:mekanist");
    private static final Id TAP = Id.parse("auram:mekanist/low_loss_winding");
    private static final Id PASSPORT = Id.parse("auram:mekanist/screened_feed");
    private static final Id GAS = Id.parse("auram:mekanist/parallel_manifold");
    private static final Id STENCIL = Id.parse("auram:mekanist/survey_return");
    private static final Id LOCK = Id.parse("auram:mekanist/service_lamp");
    private static final List<Id> powers = List.of(TAP, PASSPORT, GAS, STENCIL, LOCK);
    private static TileEntityPressurizedTube end;
    private static TileEntityPressurizedTube branch;
    private static ItemStack recovery;
    private static final List<String> messages = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static BlockPos base;
    private static int ticks;

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testMekanist") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testMekanist") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Mekanist");
                    visitor = join(server, "Neighbor");
                    base = new BlockPos(3, 165, 6);
                    player.teleportTo(3, 165, 6);
                    player.setNoGravity(true);
                }
                case 35 -> {
                    for (var actor : List.of(player, visitor)) {
                        var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
                        AuramSkills.assign(actor, MekanistProgress.SKILL);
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
            LogUtils.getLogger().error("T09 FAIL at tick " + ticks, error);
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

    private static void setUp() {
        for (var perk : powers) denied(player, perk);
        end = (TileEntityPressurizedTube) place("basic_pressurized_tube", base.south(5));
        branch = (TileEntityPressurizedTube) place("basic_pressurized_tube", end.getBlockPos().east());
        place("basic_pressurized_tube", end.getBlockPos().east(2));
        place("basic_energy_cube", end.getBlockPos().west());
    }

    private static void run(MinecraftServer server) throws Exception {
        if (ticks == 45) {
            infuse();
            passport();
            gas();
            for (var perk : List.of(TAP, PASSPORT, GAS))
                check(AuramAdapt.profile(player).unlearn(perk, 0, LearnOptions.paying()).succeeded(), "refund");
            stencil();
            clamp();
        } else if (ticks == 55) {
            var isolated = end.getTransmitter().getTransmitterNetwork();
            var line = branch.getTransmitter().getTransmitterNetwork();
            check(isolated.transmittersSize() == 1 && line.transmittersSize() == 2, "clamp split");
            long trapped = isolated.getGasTank().getStored();
            check(trapped > 0 && trapped + line.getGasTank().getStored() == 900, "gas split " + trapped);
            buy(LOCK, 3);
            recovery = item("basic_chemical_tank");
            hands(player.getMainHandItem(), recovery);
            check(tap(end.getBlockPos()).contains("reopened") && gasAmount(recovery) == trapped, "recover trapped gas");
        } else if (ticks == 65) {
            var joined = end.getTransmitter().getTransmitterNetwork();
            check(joined.transmittersSize() == 3 && joined.getGasTank().getStored() + gasAmount(recovery) == 900, "rejoin without duplication");
            for (var perk : powers) denied(visitor, perk);
            LogUtils.getLogger().info("T09 PASS tick {}. Two infusion lanes, ore route fallback, oxygen bank, native Miner searches, split and rejoined tubes.", ticks);
            server.halt(false);
        }
    }

    private static ItemStack item(String path) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mekanism", path)));
        check(!stack.isEmpty(), path);
        return stack;
    }

    private static BlockEntity place(String path, BlockPos pos) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("mekanism", path));
        player.level().setBlockAndUpdate(pos, block.defaultBlockState());
        var tile = player.level().getBlockEntity(pos);
        check(tile != null, path);
        if (tile instanceof TileEntityMekanism machine) {
            machine.getSecurity().setOwnerUUID(player.getUUID());
            drive(machine, 1);
        }
        return tile;
    }

    private static void drive(TileEntityMekanism machine, int count) {
        var energy = machine.getEnergyContainers(null).get(0);
        energy.setEnergy(energy.getMaxEnergy().copy());
        for (int tick = 0; tick < count; tick++) {
            if (energy.isEmpty()) energy.setEnergy(energy.getMaxEnergy().copy());
            TileEntityMekanism.tickServer(player.level(), machine.getBlockPos(), machine.getBlockState(), machine);
        }
    }

    private static IInventorySlot input(TileEntityMekanism machine, int lane) {
        return machine.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).toList().get(lane);
    }

    private static IInventorySlot output(TileEntityMekanism machine, int lane) {
        return machine.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).toList().get(lane);
    }

    private static long infusion(ItemStack tank) {
        return tank.getCapability(Capabilities.INFUSION_HANDLER).orElseThrow(AssertionError::new).getChemicalInTank(0).getAmount();
    }

    private static void infuse() {
        var machine = (TileEntityMetallurgicInfuser) place("metallurgic_infuser", base);
        machine.infusionTank.setStack(new InfusionStack(MekanismInfuseTypes.BIO.get(), 10));
        input(machine, 0).setStack(new ItemStack(Items.DIRT));
        drive(machine, 210);
        check(output(machine, 0).getStack().is(Items.PODZOL) && MekanistProgress.has(player, "work/infuse"), "nonmetal XP");
        denied(player, TAP);
        output(machine, 0).setEmpty();
        machine.infusionTank.setStack(new InfusionStack(MekanismInfuseTypes.CARBON.get(), 50));
        input(machine, 0).setStack(new ItemStack(Items.IRON_INGOT));
        drive(machine, 210);
        check(output(machine, 0).getStack().is(item("enriched_iron").getItem()) && machine.infusionTank.getStored() == 40, "iron infused");
        buy(TAP, 1);
        var carbon = item("basic_chemical_tank");
        hands(carbon, ItemStack.EMPTY);
        tap(base);
        check(machine.infusionTank.isEmpty() && infusion(carbon) == 40, "stored carbon");
        buy(TAP, 2);
        machine.infusionTank.setStack(new InfusionStack(MekanismInfuseTypes.REDSTONE.get(), 60));
        var redstone = item("basic_chemical_tank");
        hands(carbon, ItemStack.EMPTY);
        check(tap(base).contains("spare") && machine.infusionTank.getStored() == 60, "no spare");
        hands(carbon, redstone);
        tap(base);
        check(infusion(redstone) == 60 && infusion(carbon) == 0 && machine.infusionTank.getStored() == 40, "swap");
        hands(carbon, ItemStack.EMPTY);
        tap(base);
        buy(TAP, 3);
        var factory = (TileEntityMetallurgicInfuserFactory) place("basic_infusing_factory", base.east());
        hands(carbon, new ItemStack(Items.STICK));
        tap(factory.getBlockPos());
        player.getInventory().selected = 1;
        hands(redstone, new ItemStack(Items.STICK, 2));
        tap(factory.getBlockPos());
        var shared = new InfusionStack(MekanismInfuseTypes.CARBON.get(), 5);
        factory.getInfusionTank().setStack(shared);
        input(factory, 0).setStack(new ItemStack(Items.IRON_INGOT));
        input(factory, 1).setStack(item("ingot_osmium"));
        drive(factory, 210);
        check(output(factory, 0).getStack().is(item("enriched_iron").getItem()) && output(factory, 1).getStack().is(item("basic_control_circuit").getItem()), "factory results");
        check(infusion(carbon) == 30 && infusion(redstone) == 40 && factory.getInfusionTank().getStored() == 5, "lane debits");
        enabled(TAP, false);
        input(factory, 0).setStack(new ItemStack(Items.IRON_INGOT));
        drive(factory, 210);
        check(infusion(carbon) == 30 && output(factory, 0).getCount() == 1, "disabled lane");
        player.getInventory().selected = 2;
    }

    private static void passport() {
        var chamber = (TileEntityMekanism) place("enrichment_chamber", base.east(2));
        input(chamber, 0).setStack(new ItemStack(Items.IRON_ORE));
        drive(chamber, 210);
        var result = output(chamber, 0);
        check(result.getCount() == 2, "enriched ore");
        buy(PASSPORT, 1);
        var ore = new ItemStack(Items.IRON_ORE, 2);
        hands(new ItemStack(Items.PAPER), ore);
        check(tap(chamber.getBlockPos()).contains("Energized Smelter") && ore.getCount() == 2, "trace");
        buy(PASSPORT, 2);
        place("chemical_injection_chamber", base.east(3));
        place("energized_smelter", base.east(4));
        result.setStack(result.getStack().copyWithCount(64));
        String problems = tap(chamber.getBlockPos());
        check(problems.contains("needs") && problems.contains("output full") && ore.getCount() == 2, "gas and output stops");
        result.setEmpty();
        buy(PASSPORT, 3);
        hands(new ItemStack(Items.CLOCK), ore);
        check(tap(chamber.getBlockPos()).contains("Sent 1 to Enrichment Chamber") && ore.getCount() == 1 && input(chamber, 0).getCount() == 1, "short route");
        drive(chamber, 210);
        check(result.getCount() == 2, "short batch");
    }

    private static long gasAmount(ItemStack tank) {
        return tank.getCapability(Capabilities.GAS_HANDLER).orElseThrow(AssertionError::new).getChemicalInTank(0).getAmount();
    }

    private static void gas() {
        var outlet = base.east(5);
        var separator = (TileEntityElectrolyticSeparator) place("electrolytic_separator", outlet);
        separator.fluidTank.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        drive(separator, 100);
        var oxygen = separator.rightTank.getStored();
        check(oxygen > 0 && separator.rightTank.getType() == MekanismGases.OXYGEN.get(), "water separated");
        buy(GAS, 1);
        var tank = item("basic_chemical_tank");
        hands(tank, new ItemStack(Items.TORCH));
        tap(outlet);
        long saved = gasAmount(tank);
        check(saved > 0 && saved + separator.rightTank.getStored() == oxygen, "bank balance");
        buy(GAS, 2);
        var gear = item("scuba_tank");
        hands(tank, gear);
        tap(base);
        check(gasAmount(gear) > 0 && gasAmount(gear) + gasAmount(tank) == saved, "breathing rig");
        drive(separator, 100);
        long total = separator.rightTank.getStored() + gasAmount(tank);
        hands(tank, new ItemStack(Items.TORCH));
        tap(outlet);
        buy(GAS, 3);
        place("electrolytic_separator", base.east(6));
        hands(tank, new ItemStack(Items.LEVER));
        check(tap(base.east(6)).contains("Dock") && gasAmount(tank) > 0, "wrong dock");
        tap(outlet);
        check(separator.rightTank.getStored() == total && gasAmount(tank) == 0, "docked");
    }

    private static void search(TileEntityDigitalMiner miner) throws Exception {
        miner.start();
        miner.searcher.join(2000);
        check(!miner.searcher.isAlive() && miner.getToMine() > 0, "native miner search");
    }

    private static boolean ore(BlockPos pos) {
        return player.level().getBlockState(pos).is(Blocks.IRON_ORE);
    }

    private static void draw(BlockPos first, BlockPos last, ItemStack off) {
        hands(new ItemStack(Items.STICK), off);
        tap(first);
        check(tap(last).contains("saved"), "save shape");
    }

    private static void stencil() throws Exception {
        var site = base.east(8).south(5);
        var miner = (TileEntityDigitalMiner) place("digital_miner", site);
        miner.setRadiusFromPacket(4);
        miner.setMaxYFromPacket(site.getY() + 1);
        miner.setMinYFromPacket(site.getY() - 2);
        miner.getFilterManager().addFilter(new MinerItemStackFilter(new ItemStack(Items.IRON_ORE)));
        var outside = site.north(3);
        var inside = outside.east();
        var support = inside.east();
        var last = support.east();
        player.level().setBlockAndUpdate(outside, Blocks.IRON_ORE.defaultBlockState());
        search(miner);
        drive(miner, 100);
        check(!ore(outside) && MekanistProgress.has(player, "work/miner"), "mine");
        denied(player, STENCIL);
        hands(ItemStack.EMPTY, ItemStack.EMPTY);
        var output = miner.getInventorySlots(null).stream().map(slot -> slot.getStack()).filter(stack -> !stack.isEmpty()).findFirst().orElseThrow().copy();
        int count = player.getInventory().countItem(output.getItem());
        check(tap(site).contains("Collected") && player.getInventory().countItem(output.getItem()) == count + output.getCount()
                && miner.getInventorySlots(null).stream().noneMatch(slot -> slot.getStack().is(output.getItem())), "collect mined ore " + output);
        buy(STENCIL, 1);
        for (var pos : List.of(outside, inside, support, last)) player.level().setBlockAndUpdate(pos, Blocks.IRON_ORE.defaultBlockState());
        hands(new ItemStack(Items.STICK), ItemStack.EMPTY);
        tap(site);
        draw(inside, support, ItemStack.EMPTY);
        search(miner);
        drive(miner, 200);
        check(ore(outside) && !ore(inside) && !ore(support) && ore(last), "boundary " + List.of(ore(outside), ore(inside), ore(support), ore(last))
                + " remaining " + miner.getToMine() + " active " + miner.isRunning() + " energy " + miner.getEnergyContainer().getEnergy());
        buy(STENCIL, 2);
        for (var pos : List.of(inside, support)) player.level().setBlockAndUpdate(pos, Blocks.IRON_ORE.defaultBlockState());
        draw(support, support, new ItemStack(Items.SHEARS));
        search(miner);
        drive(miner, 200);
        check(ore(outside) && !ore(inside) && ore(support) && ore(last), "protected support");
        buy(STENCIL, 3);
        draw(last, last, new ItemStack(Items.BRICKS));
        draw(outside, outside, new ItemStack(Items.DIRT));
        var slots = miner.getInventorySlots(null);
        check(slots.get(8).insertItem(new ItemStack(Items.BRICKS, 2), Action.EXECUTE, AutomationType.MANUAL).isEmpty(), "brick supply");
        search(miner);
        enabled(STENCIL, false);
        drive(miner, 100);
        check(!miner.isRunning() && miner.getEnergyContainer().getEnergy().equals(miner.getEnergyContainer().getMaxEnergy()) && ore(last), "disabled miner");
        enabled(STENCIL, true);
        miner.start();
        drive(miner, 200);
        check(player.level().getBlockState(last).is(Blocks.BRICKS) && slots.get(8).getCount() == 1 && ore(outside), "queue waits for dirt");
        slots.get(9).insertItem(new ItemStack(Items.DIRT, 2), Action.EXECUTE, AutomationType.MANUAL);
        drive(miner, 150);
        check(player.level().getBlockState(outside).is(Blocks.DIRT) && slots.get(9).getCount() == 1 && ore(support), "next filler");
        hands(new ItemStack(Items.STICK), new ItemStack(Items.PAPER));
        check(tap(site).contains("erased") && !MinerStencil.present(miner), "erase");
    }

    private static void clamp() {
        var configurator = item("configurator");
        hands(configurator, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        player.teleportTo(3.5, 165, 4.5);
        configurator.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false)));
        buy(LOCK, 1);
        var tube = end.getTransmitter();
        var line = tube.getTransmitterNetwork();
        check(line.transmittersSize() == 3, "connected line");
        line.getGasTank().setStack(new GasStack(MekanismGases.OXYGEN.get(), 900));
        tube.setConnectionTypeRaw(Direction.WEST, ConnectionType.NONE);
        hands(configurator, ItemStack.EMPTY);
        check(tap(end.getBlockPos()).contains("west: closed"), "closed side");
        buy(LOCK, 2);
        hands(configurator, new ItemStack(Items.IRON_BARS));
        check(tap(end.getBlockPos()).contains("isolated"), "isolate");
    }

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("T09 gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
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
        LogUtils.getLogger().info("T09 tap {}: {}", pos, messages);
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
