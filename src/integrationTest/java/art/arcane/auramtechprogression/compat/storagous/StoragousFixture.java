package art.arcane.auramtechprogression.compat.storagous;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.apiimpl.API;
import com.refinedmods.refinedstorage.apiimpl.network.node.CrafterNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.ImporterNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.NetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.diskmanipulator.DiskManipulatorNetworkNode;
import com.refinedmods.refinedstorage.blockentity.ControllerBlockEntity;
import com.refinedmods.refinedstorage.inventory.player.PlayerSlot;
import com.refinedmods.refinedstorage.item.PatternItem;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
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

import static art.arcane.auramtechprogression.compat.storagous.StoragousAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class StoragousFixture {
    private static final BlockPos BASE = TechPlaytest.site("Storagous");
    private static final Id SKILL = Id.parse("auram:storagous");
    private static final List<String> MESSAGES = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer neighbor;
    private static ServerLevel level;

    private static ServerPlayer join(String name) {
        var actor = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        TechPlaytest.join(actor, packet -> {
            if (actor == player && packet instanceof ClientboundSystemChatPacket chat) MESSAGES.add(chat.content().getString());
            if (actor == player && packet instanceof ClientboundSetActionBarTextPacket bar) MESSAGES.add(bar.getText().getString());
        });
        return actor;
    }

    @SubscribeEvent
    public static void test(TickEvent.ServerTickEvent event) {
        if (!TechPlaytest.active("Storagous", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Storagous");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            StoragousProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            exercise();
            TechPlaytest.finish("Storagous", null);
            LogUtils.getLogger().info("STORAGOUS PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("STORAGOUS FAIL", failure);
            TechPlaytest.finish("Storagous", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("STORAGOUS OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(StoragousProgress.has(player, perk.proof) && !StoragousProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && StoragousAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> StoragousAdaptations.rank(player, perk), stock);
    }

    private static final BlockPos GRID = BASE.north();
    private static INetwork network;
    private static final BlockPos BUS = BASE.west(2);
    private static final BlockPos OTHER = BASE.east(2);

    private static ItemStack item(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(StoragousProgress.id(id)));
        if (stack.isEmpty()) throw new AssertionError("Unknown item " + id);
        return stack;
    }

    private static void place(BlockPos pos, String id) {
        var block = BuiltInRegistries.BLOCK.get(StoragousProgress.id(id));
        if (block == Blocks.AIR) throw new AssertionError("Unknown block " + id);
        var state = block.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        block.setPlacedBy(level, pos, state, player, new ItemStack(block));
        if (FieldKit.node(player, pos) instanceof NetworkNode node) node.setOwner(player.getUUID());
    }

    private static int stock(Item item) {
        return network.getItemStorageCache().getList().getCount(new ItemStack(item));
    }

    private static void pickup(Item item, int count) {
        var drop = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), new ItemStack(item, count));
        drop.setNoPickUpDelay();
        level.addFreshEntity(drop);
        drop.playerTouch(player);
    }

    private static void use(BlockPos pos, Direction face) {
        check(TechPlaytest.sneakUse(player, pos, face), "control " + pos.toShortString() + " reach " + player.canReach(pos, 0)
                + " from " + player.position() + " tool " + player.getMainHandItem() + "/" + player.getOffhandItem());
    }

    private static void unlockControl(Perk perk, BlockPos pos, Direction face) {
        var tool = player.getMainHandItem().copy();
        var held = player.getOffhandItem().copy();
        int stored = stock(tool.getItem());
        unlock(perk, () -> {
            MESSAGES.clear();
            return !TechPlaytest.sneakUse(player, pos, face) && MESSAGES.isEmpty()
                    && ItemStack.matches(tool, player.getMainHandItem()) && ItemStack.matches(held, player.getOffhandItem())
                    && stock(tool.getItem()) == stored;
        });
    }

    private static void exercise() {
        place(BASE, "controller");
        place(GRID, "grid");
        place(BASE.west(), "1k_storage_block");
        place(BASE.east(), "disk_manipulator");
        place(BASE.south(), "crafter");
        place(BASE.above(), "wireless_transmitter");
        ((NetworkNode) FieldKit.node(player, BASE.above())).onDirectionChanged(Direction.DOWN);
        place(BUS, "importer");
        place(OTHER, "importer");
        var bus = (ImporterNetworkNode) FieldKit.node(player, BUS);
        bus.onDirectionChanged(Direction.WEST);
        ((NetworkNode) FieldKit.node(player, OTHER)).onDirectionChanged(Direction.EAST);
        level.setBlockAndUpdate(BUS.west(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(OTHER.east(), Blocks.BARREL.defaultBlockState());
        var input = (Container)level.getBlockEntity(BUS.west());
        var other = (Container)level.getBlockEntity(OTHER.east());
        network = ((ControllerBlockEntity) level.getBlockEntity(BASE)).getNetwork();
        network.getEnergyStorage().receiveEnergy(100000, false);
        network.update();
        network.getNodeGraph().invalidate(Action.PERFORM, level, BASE);
        for (var entry : network.getNodeGraph().all()) entry.getNode().update();
        check(network.canRun() && bus.getNetwork() == network, "powered network " + network.getNodeGraph().all().size());
        input.setItem(0, new ItemStack(Items.DIRT));
        for (int tick = 0; tick < 40; tick++) bus.update();
        check(stock(Items.DIRT) == 1, "native bus transfer");
        player.setItemInHand(InteractionHand.OFF_HAND, item("improved_processor"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 3));
        unlockControl(Perk.BUS, BUS, Direction.NORTH);
        use(BUS, Direction.NORTH);
        pickup(Items.COAL, 7);
        FieldKit.dock(player, network, GRID);
        check(input.countItem(Items.COAL) == 7 && player.getInventory().countItem(Items.COAL) == 3, "only new pickups docked");
        learn(Perk.BUS, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT));
        use(OTHER, Direction.NORTH);
        pickup(Items.IRON_INGOT, 4);
        pickup(Items.COAL, 2);
        FieldKit.dock(player, network, GRID);
        check(other.countItem(Items.IRON_INGOT) == 4 && input.countItem(Items.COAL) == 9, "separate lines");
        learn(Perk.BUS, 3);
        var disk = item("1k_storage_disk");
        disk.getItem().inventoryTick(disk, level, player, 0, true);
        var store = API.instance().getStorageDiskManager(level).getByStack(disk);
        store.insert(new ItemStack(Items.STONE), 1, Action.PERFORM);
        var manip = (DiskManipulatorNetworkNode) FieldKit.node(player, BASE.east());
        manip.getInputDisks().insertItem(0, disk, false);
        for (int tick = 0; tick < 40; tick++) manip.update();
        check(stock(Items.STONE) == 1, "disk moved stock");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
        unlockControl(Perk.DISK, GRID, Direction.UP);
        use(GRID, Direction.UP);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CLAY_BALL));
        network.insertItem(new ItemStack(Items.COBBLESTONE), 1500, Action.PERFORM);
        use(GRID, Direction.WEST);
        check(player.getMainHandItem().is(Items.CLAY_BALL) && stock(Items.STONE) == 1, "full grid leaves both sides intact");
        network.extractItem(new ItemStack(Items.COBBLESTONE), 1500, Action.PERFORM);
        use(GRID, Direction.WEST);
        check(player.getMainHandItem().is(Items.STONE) && stock(Items.CLAY_BALL) == 1, "real hotbar exchange");
        learn(Perk.DISK, 2);
        var inventory = player.getInventory();
        inventory.setItem(39, new ItemStack(Items.IRON_HELMET));
        inventory.setItem(14, new ItemStack(Items.APPLE));
        use(GRID, Direction.UP);
        inventory.setItem(39, ItemStack.EMPTY);
        inventory.setItem(14, ItemStack.EMPTY);
        network.insertItem(new ItemStack(Items.IRON_HELMET), 1, Action.PERFORM);
        use(GRID, Direction.WEST);
        check(stock(Items.IRON_HELMET) == 1, "missing supply leaves armor in storage");
        network.insertItem(new ItemStack(Items.APPLE), 1, Action.PERFORM);
        use(GRID, Direction.WEST);
        check(inventory.getItem(39).is(Items.IRON_HELMET) && inventory.getItem(14).is(Items.APPLE), "armor and food exchange");
        learn(Perk.DISK, 3);
        var crafter = (CrafterNetworkNode) FieldKit.node(player, BASE.south());
        var pattern = item("pattern");
        PatternItem.setToCurrentVersion(pattern);
        PatternItem.setInputSlot(pattern, 0, new ItemStack(Items.OAK_LOG));
        PatternItem.setOutputSlot(pattern, 0, new ItemStack(Items.OAK_PLANKS, 4));
        PatternItem.setExact(pattern, true);
        crafter.getPatternInventory().setStackInSlot(0, pattern);
        network.getCraftingManager().invalidate();
        check(network.getCraftingManager().getPattern(new ItemStack(Items.OAK_PLANKS)) != null, "real pattern available");
        inventory.setItem(0, new ItemStack(Items.OAK_PLANKS, 4));
        use(GRID, Direction.UP);
        inventory.setItem(0, ItemStack.EMPTY);
        network.insertItem(new ItemStack(Items.OAK_LOG), 1, Action.PERFORM);
        use(GRID, Direction.DOWN);
        for (int tick = 0; tick < 80; tick++) network.update();
        check(stock(Items.OAK_PLANKS) == 4, "Crafter produced missing supplies");
        use(GRID, Direction.WEST);
        player.setItemInHand(InteractionHand.OFF_HAND, item("pattern"));
        inventory.setItem(0, new ItemStack(Items.OAK_PLANKS, 8));
        unlockControl(Perk.CRAFTER, GRID, Direction.WEST);
        use(GRID, Direction.WEST);
        message("Request open");
        learn(Perk.CRAFTER, 2);
        use(GRID, Direction.WEST);
        message("Missing 2");
        learn(Perk.CRAFTER, 3);
        use(GRID, Direction.WEST);
        network.insertItem(new ItemStack(Items.OAK_LOG), 1, Action.PERFORM);
        check(network.extractItem(new ItemStack(Items.OAK_LOG), 1, Action.PERFORM).isEmpty(), "reserved first delivery");
        network.insertItem(new ItemStack(Items.OAK_LOG), 1, Action.PERFORM);
        player.tickCount += 20 - player.tickCount % 20;
        FieldKit.get(player).order.tick(player);
        for (int tick = 0; tick < 100; tick++) network.update();
        check(stock(Items.OAK_PLANKS) == 8 && stock(Items.OAK_LOG) == 0, "auto-start consumed both inputs");
        wireless(input);
    }

    private static void wireless(Container input) {
        var grid = item("wireless_grid");
        player.setItemInHand(InteractionHand.OFF_HAND, grid);
        var energy = grid.getCapability(ForgeCapabilities.ENERGY).orElseThrow(AssertionError::new);
        energy.receiveEnergy(50000, false);
        var hit = new BlockHitResult(Vec3.atCenterOf(BASE), Direction.UP, BASE, false);
        grid.getItem().useOn(new UseOnContext(player, InteractionHand.OFF_HAND, hit));
        check(Wireless.inRange(player, network, grid), "native transmitter available");
        int before = energy.getEnergyStored();
        pickup(Items.COAL, 4);
        network.getNetworkItemManager().open(player, grid, PlayerSlot.getSlotForHand(player, InteractionHand.OFF_HAND));
        check(energy.getEnergyStored() < before && input.countItem(Items.COAL) == 13, "paid wireless dock");
        player.closeContainer();
        TechPlaytest.unbindCompass(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COMPASS));
        unlockControl(Perk.RANGE, BASE, Direction.UP);
        use(BASE, Direction.UP);
        message("inside coverage");
        learn(Perk.RANGE, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FEATHER));
        use(BASE, Direction.UP);
        message("Tower offset");
        learn(Perk.RANGE, 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, item("wireless_transmitter"));
        use(BASE, Direction.UP);
        message("edge samples");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ARROW));
        unlockControl(Perk.BATTERY, GRID, Direction.UP);
        use(GRID, Direction.UP);
        before = energy.getEnergyStored();
        pickup(Items.ARROW, 6);
        check(stock(Items.ARROW) == 6 && energy.getEnergyStored() < before, "paid magnet");
        learn(Perk.BATTERY, 2);
        use(GRID, Direction.UP);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ARROW, 63));
        use(GRID, Direction.UP);
        pickup(Items.ARROW, 4);
        check(stock(Items.ARROW) == 9 && player.getInventory().countItem(Items.ARROW) == 64, "keep one stack");
        learn(Perk.BATTERY, 3);
        player.getMainHandItem().shrink(5);
        FieldKit.get(player).wireless.tick(player);
        check(stock(Items.ARROW) == 4 && player.getInventory().countItem(Items.ARROW) == 64, "restocked arrows");
        player.setPos(Vec3.atCenterOf(BASE.above(100)));
        player.getMainHandItem().shrink(2);
        FieldKit.get(player).wireless.tick(player);
        check(stock(Items.ARROW) == 4, "no restock beyond coverage");
    }
}
