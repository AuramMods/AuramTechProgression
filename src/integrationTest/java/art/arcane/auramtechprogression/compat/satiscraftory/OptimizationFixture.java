package art.arcane.auramtechprogression.compat.satiscraftory;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.satiscraftory.block.*;
import art.arcane.satiscraftory.block.entity.*;
import art.arcane.satiscraftory.data.filter.SplitterOutput;
import art.arcane.satiscraftory.data.route.BeltRouteMode;
import art.arcane.satiscraftory.interaction.BeltTargeting;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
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

import static art.arcane.auramtechprogression.compat.satiscraftory.OptimizationAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class OptimizationFixture {
    private static final BlockPos BASE = TechPlaytest.site("Optimization");
    private static final Id SKILL = Id.parse("auram:optimization");
    private static final List<String> MESSAGES = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer neighbor;
    private static ServerLevel level;
    private static int alarms;

    private static ServerPlayer join(String name) {
        var actor = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        TechPlaytest.join(actor, packet -> {
            if (actor == player && packet instanceof ClientboundSystemChatPacket chat) MESSAGES.add(chat.content().getString());
            if (actor == player && packet instanceof ClientboundSoundPacket sound && sound.getSound().value() == SoundEvents.FIRE_EXTINGUISH) alarms++;
        });
        return actor;
    }

    @SubscribeEvent
    public static void test(TickEvent.ServerTickEvent event) {
        if (!TechPlaytest.active("Optimization", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Optimization");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            OptimizationProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            exercise();
            TechPlaytest.finish("Optimization", null);
            LogUtils.getLogger().info("OPTIMIZATION PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("OPTIMIZATION FAIL", failure);
            TechPlaytest.finish("Optimization", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("OPTIMIZATION OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(OptimizationProgress.has(player, perk.proof) && !OptimizationProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && OptimizationAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> OptimizationAdaptations.rank(player, perk), stock);
    }

    private static BlockEntity place(BlockPos pos, String name, Direction facing) {
        var state = BuiltInRegistries.BLOCK.get(OptimizationProgress.id(name)).defaultBlockState();
        if (state.isAir()) throw new AssertionError(name);
        level.setBlockAndUpdate(pos, state.setValue(ConveyorBlock.FACING, facing));
        var node = level.getBlockEntity(pos);
        if (!(node instanceof ConveyorBlockEntity)) OptimizationProgress.inspectPlacement(player, node);
        return node;
    }

    private static Container barrel(BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        return (Container) level.getBlockEntity(pos);
    }

    private static IItemHandler input(BlockEntity machine) {
        return machine.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST).orElseThrow(AssertionError::new);
    }

    private static void feed(BlockEntity machine, ItemStack stack) {
        check(ItemHandlerHelper.insertItem(input(machine), stack, false).isEmpty(), "feed " + stack);
    }

    private static void hold(net.minecraft.world.item.Item item) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
    }

    private static void unlockControl(Perk perk, BlockPos pos) {
        player.setPos(Vec3.atBottomCenterOf(pos.north(2)));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
        player.setOldPosAndRot();
        try {
            var actions = AdaptActions.class.getDeclaredField("ACTIONS");
            actions.setAccessible(true);
            var action = ((java.util.Map<?, ?>) actions.get(null)).get("optimization:line");
            var method = action.getClass().getDeclaredMethod("handler");
            method.setAccessible(true);
            var handler = (AdaptActions.Handler) method.invoke(action);
            unlock(perk, () -> !handler.handle(player, AdaptActions.Phase.START));
            check(handler.handle(player, AdaptActions.Phase.START), "action handled for " + perk);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void exercise() {
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.REDSTONE_TORCH));
        var floor = FactoryFloor.get(player);
        var smelter = (SmelterBlockEntity)place(BASE, "smelter", Direction.WEST);
        var output = barrel(BASE.east());
        var power = smelter.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new);
        power.receiveEnergy(1000, false);
        feed(smelter, new ItemStack(Items.RAW_IRON));
        check(output.countItem(Items.IRON_INGOT) == 1 && power.getEnergyStored() == 0, "native paid smelt");
        int beforeAlarm = alarms;
        unlock(Perk.THERMAL, () -> !input(smelter).insertItem(0, new ItemStack(Items.RAW_IRON), false).isEmpty()
                && alarms == beforeAlarm && power.getEnergyStored() == 0);
        check(!input(smelter).insertItem(0, new ItemStack(Items.RAW_IRON), false).isEmpty(), "empty machine refuses without spend");
        check(alarms == beforeAlarm + 1, "one low power hiss");
        learn(Perk.THERMAL, 2);
        hold(Items.COMPASS);
        floor.traffic.use(player, smelter, BASE, Direction.UP);
        message("Low power");
        learn(Perk.THERMAL, 3);
        var lamp = BASE.south();
        level.setBlockAndUpdate(lamp, Blocks.REDSTONE_LAMP.defaultBlockState());
        hold(Items.REDSTONE_LAMP);
        floor.traffic.use(player, null, lamp, Direction.UP);
        var second = (SmelterBlockEntity)place(BASE.north(), "smelter", Direction.WEST);
        var blocked = barrel(BASE.north().east());
        for (int slot = 0; slot < blocked.getContainerSize(); slot++) blocked.setItem(slot, new ItemStack(Items.DIRT, 64));
        second.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new).receiveEnergy(1000, false);
        var refused = input(second).insertItem(0, new ItemStack(Items.SAND), false);
        check(refused.getCount() == 1, "full output refuses sand");
        check(OptimizationAdaptations.permits(player, Perk.THERMAL, 3, lamp, true), "alarm edit permission at " + lamp + " from " + player.position());
        check(level.getBlockState(lamp).getValue(RedstoneLampBlock.LIT), "blocked output lights control lamp");
        var pos = BASE.south(3);
        var machine = (CraftingMachineBlockEntity)place(pos, "assembler", Direction.EAST);
        var bin = barrel(pos.east());
        machine.setTemplate(new ItemStack(Items.STONE_BRICKS));
        var energy = machine.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new);
        energy.receiveEnergy(6000, false);
        feed(machine, new ItemStack(Items.STONE, 4));
        check(bin.countItem(Items.STONE_BRICKS) == 4 && machine.powerStored() == 5000, "real assembler output");
        hold(Items.BOOK);
        unlockControl(Perk.EFFICIENT, pos);
        message("Saved 1 recipes");
        learn(Perk.EFFICIENT, 2);
        machine.setTemplate(new ItemStack(Items.STICK));
        feed(machine, new ItemStack(Items.OAK_PLANKS));
        hold(Items.PAPER);
        floor.line.use(player, machine);
        check(machine.template().is(Items.STONE_BRICKS) && player.getInventory().countItem(Items.OAK_PLANKS) == 1, "switch drains old stock");
        learn(Perk.EFFICIENT, 3);
        machine.setTemplate(new ItemStack(Items.STICK));
        player.setShiftKeyDown(true);
        floor.line.use(player, machine);
        player.setShiftKeyDown(false);
        feed(machine, new ItemStack(Items.STONE, 8));
        floor.line.tick(player);
        check(machine.template().is(Items.STICK) && bin.countItem(Items.STONE_BRICKS) == 8 && machine.powerStored() == 4000
                && player.getInventory().countItem(Items.STONE) == 4, "one batch and automatic switch back, no RF discount");
        var store = barrel(pos.above());
        machine.setTemplate(new ItemStack(Items.STONE_BRICKS));
        hold(Items.HOPPER);
        unlockControl(Perk.STAGING, pos);
        player.tickCount = 200;
        store.setItem(0, new ItemStack(Items.STONE, 3));
        floor.line.tick(player);
        check(store.countItem(Items.STONE) == 3 && machine.inputLimit(new ItemStack(Items.STONE)) == 4, "partial set waits");
        store.setItem(0, new ItemStack(Items.STONE, 4));
        floor.line.tick(player);
        check(store.isEmpty() && machine.inputInventory().getStackInSlot(0).getCount() == 4, "whole staged batch");
        learn(Perk.STAGING, 2);
        hold(Items.DIAMOND_BLOCK);
        floor.line.use(player, machine);
        store.setItem(0, new ItemStack(Items.DIAMOND, 9));
        floor.line.tick(player);
        check(store.countItem(Items.DIAMOND) == 9 && machine.template().is(Items.STONE_BRICKS), "next recipe isolated");
        CraftingMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
        floor.line.tick(player);
        check(machine.inputInventory().getStackInSlot(0).getCount() == 9 && machine.template().is(Items.DIAMOND_BLOCK), "second recipe staged");
        learn(Perk.STAGING, 3);
        CraftingMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
        var peer = (CraftingMachineBlockEntity)place(pos.north(), "assembler", Direction.EAST);
        peer.setTemplate(new ItemStack(Items.DIAMOND_BLOCK));
        hold(Items.HOPPER);
        floor.line.use(player, peer);
        barrel(pos.north().above()).setItem(0, new ItemStack(Items.DIAMOND, 9));
        floor.line.tick(player);
        check(machine.inputInventory().getStackInSlot(0).getCount() == 9 && peer.inputInventory().getStackInSlot(0).isEmpty(), "oldest order shares second barrel");
        routing(floor);
        belts(floor);
    }

    private static void send(SmartSplitterBlockEntity smart) {
        feed(smart, new ItemStack(Items.GOLD_INGOT));
        SplitterBlockEntity.serverTick(level, smart.getBlockPos(), smart.getBlockState(), smart);
    }

    private static void routing(FactoryFloor floor) {
        var pos = BASE.west(3);
        var smart = (SmartSplitterBlockEntity)place(pos, "smart_splitter", Direction.WEST);
        var middle = barrel(pos.east());
        send(smart);
        check(middle.countItem(Items.GOLD_INGOT) == 1, "native smart routing");
        level.removeBlock(pos.east(), false);
        send(smart);
        hold(Items.COMPASS);
        unlockControl(Perk.READOUT, pos);
        message("Blocked splitter");
        learn(Perk.READOUT, 2);
        middle = barrel(pos.east());
        var backup = barrel(pos.north());
        smart.cycleMode(SplitterOutput.LEFT);
        hold(Items.LEVER);
        floor.traffic.use(player, smart, pos, Direction.WEST);
        SplitterBlockEntity.serverTick(level, pos, smart.getBlockState(), smart);
        check(backup.countItem(Items.GOLD_INGOT) == 1 && middle.isEmpty(), "divert to existing overflow");
        floor.traffic.use(player, smart, pos, Direction.WEST);
        learn(Perk.READOUT, 3);
        var side = barrel(pos.south());
        hold(Items.REDSTONE);
        floor.traffic.use(player, smart, pos, Direction.SOUTH);
        player.getMainHandItem().grow(1);
        floor.traffic.use(player, smart, pos, Direction.EAST);
        for (int index = 0; index < 6; index++) send(smart);
        check(side.countItem(Items.GOLD_INGOT) == 2 && middle.countItem(Items.GOLD_INGOT) == 4, "2:1 lane mix");
    }

    private static ConveyorBlockEntity belt(BlockPos pos, int length) {
        var belt = (ConveyorBlockEntity)place(pos, "conveyor_1", Direction.EAST);
        belt.setEndData(pos.east(length), Direction.EAST, BeltRouteMode.STRAIGHT);
        OptimizationProgress.inspectPlacement(player, belt);
        return belt;
    }

    private static void belts(FactoryFloor floor) {
        var pos = BASE.north(4).west(2);
        var belt = belt(pos, 3);
        player.setPos(Vec3.atBottomCenterOf(pos).add(0, 0.15, 0));
        player.setXRot(90);
        player.setYRot(-90);
        feed(belt, new ItemStack(Items.COPPER_INGOT));
        var ray = BeltTargeting.playerRay(player, 1);
        long id = belt.saveWithoutMetadata().getLongArray("item_ids")[0];
        check(belt.pickUpItem(player, id, ray), "real moving pickup");
        hold(Items.FEATHER);
        var start = player.position();
        var ride = belt;
        unlock(Perk.SALVAGE, () -> {
            floor.crew.use(player, ride);
            floor.crew.tick(player);
            return player.position().equals(start);
        });
        floor.crew.use(player, belt);
        floor.crew.tick(player);
        check(player.getX() > pos.getX() + 0.6, "rider moves along belt");
        learn(Perk.SALVAGE, 2);
        place(pos.east(4), "splitter", Direction.WEST);
        var exit = belt(pos.east(5), 2);
        for (int tick = 0; tick < 22; tick++) floor.crew.tick(player);
        check(player.getX() > pos.getX() + 5, "rider took splitter exit " + player.position());
        learn(Perk.SALVAGE, 3);
        player.setPos(Vec3.atBottomCenterOf(pos).add(0, 0.15, 0));
        floor.crew.use(player, belt);
        feed(belt, new ItemStack(Items.GOLD_NUGGET));
        hold(Items.LEAD);
        floor.crew.use(player, belt);
        check(player.getInventory().countItem(Items.GOLD_NUGGET) == 1, "grabbed parcel");
        floor.crew.use(player, exit);
        check(input(exit).getStackInSlot(0).is(Items.GOLD_NUGGET) && player.getInventory().countItem(Items.GOLD_NUGGET) == 0, "posted parcel");
        hold(Items.IRON_PICKAXE);
        check(belt.destroyAt(player, player.position()), "native dismantle");
        belt = belt(pos, 3);
        feed(belt, new ItemStack(Items.COPPER_INGOT));
        hold(Items.SHEARS);
        var loaded = belt;
        unlock(Perk.RELEASE, () -> {
            floor.crew.use(player, loaded);
            return !loaded.isRemoved() && input(loaded).getStackInSlot(0).is(Items.COPPER_INGOT);
        });
        floor.crew.use(player, belt);
        check(belt.isRemoved(), "lift loaded span");
        belt = belt(pos, 3);
        floor.crew.use(player, belt);
        check(input(belt).getStackInSlot(0).is(Items.COPPER_INGOT), "restored cargo");
        learn(Perk.RELEASE, 2);
        floor.crew.use(player, belt);
        var detour = belt(pos.south(), 4);
        floor.crew.use(player, detour);
        check(input(detour).getStackInSlot(0).is(Items.COPPER_INGOT), "rerouted loaded span");
        learn(Perk.RELEASE, 3);
        floor.crew.use(player, detour);
        var parallel = belt(pos.south(2), 4);
        var source = barrel(pos.south().west());
        source.setItem(0, new ItemStack(Items.LAPIS_LAZULI));
        hold(Items.REPEATER);
        floor.crew.use(player, parallel);
        message("Bypass connected");
        var ready = parallel.saveWithoutMetadata();
        ready.putDouble("step_accumulator", 1);
        parallel.load(ready);
        ConveyorBlockEntity.serverTick(level, parallel.getBlockPos(), parallel.getBlockState(), parallel);
        check(input(parallel).getStackInSlot(0).is(Items.LAPIS_LAZULI) && source.isEmpty(), "temporary bypass takes actual input");
    }
}
