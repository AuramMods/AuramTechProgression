package art.arcane.auramtechprogression.compat.thermal;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import art.arcane.auramtechprogression.compat.projecte.EquivalenceFixture;
import cofh.thermal.dynamics.api.grid.IDuct;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import static net.minecraftforge.common.capabilities.ForgeCapabilities.*;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class ThermodynamicsFixture {
    private static final BlockPos BASE = TechPlaytest.site("Thermodynamics");
    private static final Id SKILL = Id.parse("auram:thermodynamics");
    private static final List<String> MESSAGES = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer neighbor;
    private static ServerLevel level;

    private static ServerPlayer join(String name) {
        var actor = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        TechPlaytest.join(actor, packet -> {
            if (actor == player && packet instanceof ClientboundSystemChatPacket chat) MESSAGES.add(chat.content().getString());
        });
        return actor;
    }

    @SubscribeEvent
    public static void test(TickEvent.ServerTickEvent event) {
        if (!TechPlaytest.active("Thermodynamics", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Thermodynamics");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            ThermodynamicsProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            exercise();
            TechPlaytest.finish("Thermodynamics", null);
            LogUtils.getLogger().info("THERMODYNAMICS PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("THERMODYNAMICS FAIL", failure);
            TechPlaytest.finish("Thermodynamics", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("THERMODYNAMICS OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(ThermodynamicsProgress.has(player, perk.proof) && !ThermodynamicsProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && ThermodynamicsAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> ThermodynamicsAdaptations.rank(player, perk), stock);
    }

    private static ItemStack item(String path) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ThermodynamicsProgress.id(path)));
        if (stack.isEmpty()) throw new AssertionError(path);
        return stack;
    }

    private static BlockEntity place(String path, BlockPos pos) {
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ThermodynamicsProgress.id(path)).defaultBlockState());
        MinecraftForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, Blocks.STONE.defaultBlockState(), player));
        var block = level.getBlockEntity(pos);
        if (block == null) throw new AssertionError(path);
        if (path.endsWith("_cell")) {
            try {
                var control = call(block, "reconfigControl");
                var sides = (Object[]) call(control, "getSideConfig");
                var type = sides.getClass().getComponentType();
                var both = type.getField("SIDE_BOTH").get(null);
                var configure = control.getClass().getMethod("setSideConfig", Direction.class, type);
                for (var side : Direction.values()) configure.invoke(control, side, both);
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        }
        return block;
    }

    private static Object call(Object target, String method) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            for (var candidate : type.getDeclaredMethods()) {
                if (candidate.getName().equals(method) && candidate.getParameterCount() == 0) {
                    candidate.setAccessible(true);
                    return candidate.invoke(target);
                }
            }
        }
        throw new AssertionError(method);
    }

    private static AbstractMinecart cart(String type, BlockPos pos) {
        var cart = (AbstractMinecart)BuiltInRegistries.ENTITY_TYPE.get(ThermodynamicsProgress.id(type)).create(level);
        cart.setPos(Vec3.atBottomCenterOf(pos));
        level.addFreshEntity(cart);
        return cart;
    }

    private static void exercise() throws Exception {
        var chiller = place("machine_chiller", BASE);
        var fluid = chiller.getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        var energy = chiller.getCapability(ENERGY).orElseThrow(AssertionError::new);
        for (int index = 0; index < 100; index++) energy.receiveEnergy(10000, false);
        check(fluid.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000, "Blast Chiller filled");
        check((boolean)call(chiller, "canProcessStart"), "chiller recipe");
        call(chiller, "processStart");
        int before = energy.getEnergyStored();
        for (int step = 0; step < 1000 && !(boolean)call(chiller, "canProcessFinish"); step++) call(chiller, "processTick");
        call(chiller, "processFinish");
        check(energy.getEnergyStored() < before && fluid.getFluidInTank(0).isEmpty(), "paid chill");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SNOWBALL));
        unlock(Perk.PROCESS, () -> {
            ThermalControls.cold(player, BASE);
            return !player.getMainHandItem().hasTag() && chiller.getPersistentData().getBoolean("auram.chilled");
        });
        ThermalControls.cold(player, BASE);
        check(player.getMainHandItem().hasTag() && player.getMainHandItem().getTag().getBoolean("auram.chilled")
                && !chiller.getPersistentData().getBoolean("auram.chilled"), "one charge transferred at " + player.position() + " " + MESSAGES);
        var leak = BASE.east(2);
        level.setBlockAndUpdate(leak, Blocks.WATER.defaultBlockState());
        ThermalControls.cold(player, leak);
        check(level.getBlockState(leak).is(Blocks.FROSTED_ICE), "charged freeze: " + level.getBlockState(leak) + " " + MESSAGES);
        learn(Perk.PROCESS, 2);
        ThermalControls.chill(chiller);
        ThermalControls.cold(player, BASE);
        var falls = BASE.west(3);
        for (int step = 0; step < 5; step++) level.setBlockAndUpdate(falls.above(step), Blocks.WATER.defaultBlockState());
        player.setShiftKeyDown(true);
        ThermalControls.cold(player, falls);
        check(level.getBlockState(falls.above(4)).is(Blocks.FROSTED_ICE), "stairs");
        player.setShiftKeyDown(false);
        learn(Perk.PROCESS, 3);
        var zombie = new Zombie(level);
        zombie.setPos(Vec3.atBottomCenterOf(falls.north()));
        level.addFreshEntity(zombie);
        ThermalControls.cold(player, falls);
        check(zombie.getDeltaMovement().y > 0 && level.getBlockState(falls).is(Blocks.WATER), "shatter wave");
        zombie.discard();
        heat();
        drive();
        water();
        air();
        flow();
    }

    private static void heat() throws Exception {
        var pos = BASE.south();
        var dynamo = place("dynamo_stirling", pos);
        var input = dynamo.getCapability(ITEM_HANDLER).orElseThrow(AssertionError::new);
        check(input.insertItem(0, new ItemStack(Items.COAL), false).isEmpty(), "fuel inserted");
        call(dynamo, "processStart");
        for (int tick = 0; tick < 5000; tick++) if ((int)call(dynamo, "processTick") == 0) break;
        var tank = item("fluid_reservoir");
        player.setItemInHand(InteractionHand.OFF_HAND, tank);
        int exhaust = dynamo.getPersistentData().getInt("auram.exhaust");
        unlock(Perk.HEAT, () -> {
            ThermalControls.exchange(player, pos);
            return HeatReservoir.stored(tank) == 0 && exhaust > 0
                    && dynamo.getPersistentData().getInt("auram.exhaust") == exhaust;
        });
        ThermalControls.exchange(player, pos);
        int stored = HeatReservoir.stored(tank);
        check(stored >= 300, "real exhaust " + stored);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF));
        ThermalControls.cook(player);
        check(HeatReservoir.stored(tank) == stored - 200 && player.getInventory().countItem(Items.COOKED_BEEF) == 1, "paid meal");
        learn(Perk.HEAT, 2);
        var burner = pos.east(3);
        level.setBlockAndUpdate(burner, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:blaze_burner")).defaultBlockState()
                .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        place("create:fluid_tank", burner.above());
        ThermalControls.exchange(player, burner);
        check(HeatReservoir.stored(tank) == stored - 300 && ((BlazeBurnerBlockEntity)level.getBlockEntity(burner)).getRemainingBurnTime() == 100, "boiler fuel");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        EquivalenceFixture.dispatchHeat(neighbor, player, BASE.north(3).east(3), ThermodynamicsFixture::launch);
    }

    private static void launch() {
        var bank = player.getOffhandItem();
        int ticks = HeatReservoir.stored(bank);
        var track = BASE.north(2).west(3);
        var start = player.position();
        player.setPos(Vec3.atBottomCenterOf(track.west()));
        level.setBlockAndUpdate(track.east(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(track.east().above(), Blocks.RAIL.defaultBlockState());
        level.setBlockAndUpdate(track, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.ASCENDING_EAST));
        var cart = new MinecartChest(level, track.getX()+.5, track.getY(), track.getZ()+.5);
        level.addFreshEntity(cart);
        cart.setItem(0, new ItemStack(Items.COAL));
        RailService.launch(player, cart);
        check(ticks >= 20 && HeatReservoir.stored(bank) == ticks && cart.getDeltaMovement().lengthSqr() == 0, "rank II cannot launch");
        learn(Perk.HEAT, 3);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, cart.getBoundingBox().getCenter());
        var action = new ThermalControls().action(player);
        check(action != null && action.label().startsWith("Launch cart:"), "cart targeted by Heat Exchange");
        var cargo = cart.removeItemNoUpdate(0);
        action.use().run();
        check(HeatReservoir.stored(bank) == ticks && cart.getDeltaMovement().lengthSqr() == 0, "empty cart refused");
        cart.setItem(0, cargo);
        action.use().run();
        check(HeatReservoir.stored(bank) == 0 && cart.getDeltaMovement().x > .3, "ProjectE to Thermal uphill launch");
        for (int step = 0; step < 6 && cart.getY() < track.getY() + 1; step++) cart.tick();
        check(cart.getY() >= track.getY() + 1 && cart.getItem(0).is(Items.COAL), "loaded cart climbed to " + cart.position());
        cart.setDeltaMovement(Vec3.ZERO);
        action.use().run();
        check(cart.getDeltaMovement().lengthSqr() == 0 && HeatReservoir.stored(bank) == 0, "no repeat launch");
        cart.discard();
        player.setPos(start);
    }

    private static void drive() {
        var drill = item("flux_drill");
        player.setItemInHand(InteractionHand.MAIN_HAND, drill);
        var power = drill.getCapability(ENERGY).orElseThrow(AssertionError::new);
        for (int count = 0; count < 10; count++) power.receiveEnergy(10000, false);
        var pos = BASE.south(2).east();
        var ore = Blocks.IRON_ORE.defaultBlockState();
        drill.mineBlock(level, ore, pos, player);
        int before = power.getEnergyStored();
        level.setBlockAndUpdate(pos, ore);
        unlock(Perk.DRIVE, () -> {
            ThermalArc.discharge(player, pos);
            return level.isEmptyBlock(pos.above()) && power.getEnergyStored() == before;
        });
        ThermalArc.discharge(player, pos);
        check(level.getBlockState(pos.above()).is(Blocks.LIGHT) && power.getEnergyStored() == before - 200, "paid light");
        learn(Perk.DRIVE, 2);
        var pair = List.of(new Zombie(level), new Zombie(level));
        for (var mob : pair) {
            mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            mob.setPos(Vec3.atBottomCenterOf(BASE.south(3)));
            level.addFreshEntity(mob);
        }
        ThermalArc.shock(player, pair.get(0));
        check(pair.stream().allMatch(mob -> mob.getHealth() < mob.getMaxHealth()), "chain shock");
        pair.forEach(Zombie::discard);
        learn(Perk.DRIVE, 3);
        var battery = place("energy_cell", pos.west());
        var source = battery.getCapability(ENERGY).orElseThrow(AssertionError::new);
        source.receiveEnergy(2000, false);
        var machine = place("machine_furnace", pos);
        var sink = machine.getCapability(ENERGY).orElseThrow(AssertionError::new);
        int charged = source.getEnergyStored();
        ThermalArc.discharge(player, pos);
        check(sink.getEnergyStored() > 0 && source.getEnergyStored() + sink.getEnergyStored() == charged, "battery jump: " + charged + " -> " + source.getEnergyStored() + " + " + sink.getEnergyStored() + " tool " + power.getEnergyStored());
    }

    private static void water() {
        var can = item("watering_can");
        player.setItemInHand(InteractionHand.MAIN_HAND, can);
        var water = new FluidStack(Fluids.WATER, 4000);
        can.getCapability(FLUID_HANDLER_ITEM).orElseThrow(AssertionError::new).fill(water, EXECUTE);
        var pos = BASE.south(4).west(2);
        level.setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), BuiltInRegistries.BLOCK.get(ThermodynamicsProgress.id("barley")).defaultBlockState());
        can.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        check(level.getBlockState(pos).getValue(FarmBlock.MOISTURE) == 7, "native watering");
        var home = pos.north();
        for (int index = 0; index < 5; index++) level.setBlockAndUpdate(home.east(index), Blocks.RAIL.defaultBlockState());
        var cart = cart("fluid_minecart", home);
        var fluid = cart.getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        fluid.fill(water, EXECUTE);
        var service = new RailService();
        level.setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState());
        unlock(Perk.WATER, () -> {
            service.bind(player, cart);
            service.strip(player, pos);
            cart.setDeltaMovement(.1,0,0);
            service.tick(player);
            return level.getBlockState(pos).getValue(FarmBlock.MOISTURE) == 0
                    && fluid.getFluidInTank(0).getAmount() == 4000;
        });
        cart.setDeltaMovement(Vec3.ZERO);
        service.bind(player, cart);
        player.setYRot(180);
        service.strip(player, pos);
        level.setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState());
        cart.setDeltaMovement(.1,0,0);
        service.tick(player);
        check(level.getBlockState(pos).getValue(FarmBlock.MOISTURE) == 7 && fluid.getFluidInTank(0).getAmount() == 3900, "tank irrigated first strip");
        learn(Perk.WATER, 2);
        var next = pos.east(4);
        level.setBlockAndUpdate(next, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(next.above(), Blocks.WHEAT.defaultBlockState());
        service.strip(player, next);
        cart.setPos(Vec3.atBottomCenterOf(home.east(4)));
        service.tick(player);
        check(level.getBlockState(next).getValue(FarmBlock.MOISTURE) == 7, "second stop");
        learn(Perk.WATER, 3);
        fluid.drain(3700, EXECUTE);
        service.tick(player);
        check(cart.getDeltaMovement().x < 0, "dry cart turns home");
        var depot = place("fluid_cell", home.west()).getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        int stocked = depot.fill(water, EXECUTE);
        int reserve = fluid.getFluidInTank(0).getAmount();
        cart.setPos(Vec3.atBottomCenterOf(home));
        service.tick(player);
        int gain = fluid.getFluidInTank(0).getAmount() - reserve;
        check(gain > 0 && gain + depot.getFluidInTank(0).getAmount() == stocked, "refilled at home: " + gain + " from " + stocked);
        cart.discard();
    }

    private static void air() throws Exception {
        var pos = BASE.west(2).north(2);
        var cart = cart("underwater_minecart", pos);
        level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.WATER.defaultBlockState());
        player.startRiding(cart, true);
        player.setAirSupply(200);
        cart.tick();
        player.stopRiding();
        cart.setDeltaMovement(Vec3.ZERO);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        player.setPos(Vec3.atBottomCenterOf(pos));
        player.baseTick();
        player.baseTick();
        var service = new RailService();
        int before = player.getAirSupply();
        unlock(Perk.AIR, () -> {
            RailService.connect(player, cart);
            service.tick(player);
            return player.getAirSupply() == before;
        });
        RailService.connect(player, cart);
        service.tick(player);
        check(player.getAirSupply() == before + 1, "hose breath");
        learn(Perk.AIR, 2);
        player.setPos(cart.position().add(3,0,0));
        RailService.reel(player);
        check(player.distanceToSqr(cart) < 2, "reel one");
        learn(Perk.AIR, 3);
        neighbor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        neighbor.setPos(cart.position().add(-3,0,0));
        player.setPos(cart.position().add(3,0,0));
        RailService.connect(player, cart);
        RailService.connect(neighbor, cart);
        RailService.reel(player);
        check(player.distanceToSqr(cart) < 2 && neighbor.distanceToSqr(cart) < 2, "reel consenting pair");
        cart.discard();
    }

    private static void flow() throws Exception {
        var pos = BASE.west();
        var supply = place("fluid_cell", pos.south()).getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        for (int index = 0; index < 4; index++) supply.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        var machine = place("fluid_cell", pos.north()).getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        machine.fill(new FluidStack(Fluids.WATER, 2000), EXECUTE);
        var duct = (IDuct<?, ?>) place("fluid_duct", pos);
        check((boolean)duct.getClass().getMethod("attemptAttachmentInstall", Direction.class, net.minecraft.world.entity.player.Player.class, String.class).invoke(duct, Direction.SOUTH, player, "servo"), "real servo installed");
        var grid = (IFluidHandler) duct.getGrid();
        for (int tick = 0; tick < 40 && grid.getTankCapacity(0) == 0; tick++) duct.getGrid().tick();
        var servo = duct.getAttachment(Direction.SOUTH);
        servo.wrapExternalCapability(FLUID_HANDLER, level.getBlockEntity(pos.south()).getCapability(FLUID_HANDLER, Direction.NORTH));
        servo.tick();
        check(!grid.getFluidInTank(0).isEmpty(), "servo filled grid with capacity " + grid.getTankCapacity(0) + " from " + supply.getFluidInTank(0));
        int before = supply.getFluidInTank(0).getAmount();
        var control = new FlowControl();
        unlock(Perk.PUMP, () -> {
            control.use(player, pos, Direction.SOUTH);
            return supply.getFluidInTank(0).getAmount() == before && !FlowControl.reversed(servo);
        });
        control.use(player, pos, Direction.SOUTH);
        check(supply.getFluidInTank(0).getAmount() == before + 1000 && FlowControl.reversed(servo), "reverse flow");
        learn(Perk.PUMP, 2);
        var drum = place("fluid_cell", pos.west(2)).getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        control.use(player, pos.west(2), Direction.UP);
        player.setShiftKeyDown(true);
        control.use(player, pos, Direction.SOUTH);
        check(drum.getFluidInTank(0).getAmount() == 4000 - before && grid.getFluidInTank(0).isEmpty(), "flush line");
        learn(Perk.PUMP, 3);
        var second = place("fluid_cell", pos.west(3)).getCapability(FLUID_HANDLER).orElseThrow(AssertionError::new);
        second.fill(new FluidStack(Fluids.LAVA, 1000), EXECUTE);
        control.use(player, pos.west(3), Direction.UP);
        control.use(player, pos, Direction.SOUTH);
        check(grid.getFluidInTank(0).getFluid() == Fluids.LAVA && second.getFluidInTank(0).getAmount() + grid.getFluidInTank(0).getAmount() == 1000, "switch fluid after flush");
    }
}
