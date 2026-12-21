package art.arcane.auramtechprogression.compat.networking;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyTypes;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.StorageCells;
import appeng.api.util.AEColor;
import appeng.blockentity.crafting.CraftingBlockEntity;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.misc.ChargerBlockEntity;
import appeng.blockentity.misc.InscriberBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.blockentity.storage.IOPortBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.items.tools.powered.WirelessTerminalItem;
import appeng.me.helpers.IGridConnectedBlockEntity;
import appeng.parts.automation.ExportBusPart;
import appeng.server.services.compass.CompassService;
import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.engine.player.EnginePlayerProfile;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auramprogression.AuramProgression;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.schematics.SchematicItem;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.foundation.utility.CreatePaths;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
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
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class NetworkingFixture {
    private static final Id SKILL = Id.parse("auram:networking");
    private static final List<String> messages = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static BlockPos base;
    private static int ticks;
    private static final Id CHARGE = Id.parse("auram:networking/charge_control");
    private static final Id PRINT = Id.parse("auram:networking/inscriber_efficiency");
    private static final Id FREIGHT = Id.parse("auram:networking/bus_scheduling");
    private static final Id STORAGE = Id.parse("auram:networking/cell_migration");
    private static final Id RESCUE = Id.parse("auram:networking/assembler_tuning");
    private static final Id ORDER = Id.parse("auram:networking/signal_reach");
    private static DriveBlockEntity drive;
    private static ChargerBlockEntity charger;
    private static InscriberBlockEntity logic;
    private static InscriberBlockEntity silicon;
    private static InscriberBlockEntity assembly;
    private static IOPortBlockEntity port;
    private static CraftingBlockEntity cpu;
    private static PatternProviderBlockEntity alternate;
    private static ChestBlockEntity output;
    private static ChestBlockEntity destination;
    private static ExportBusPart bus;
    private static IGrid grid;
    private static Future<ICraftingPlan> plan;
    private static int phase;

    private static void place(BlockPos pos, Block block) {
        player.level().setBlockAndUpdate(pos, block.defaultBlockState());
        if (player.level().getBlockEntity(pos) instanceof IGridConnectedBlockEntity machine) {
            machine.getMainNode().setOwningPlayer(player);
        }
    }

    private static ItemStack cell(AEItemKey key, int count) {
        var stack = AEItems.ITEM_CELL_1K.stack();
        var storage = StorageCells.getCellInventory(stack, null);
        check(storage.insert(key, count, Actionable.MODULATE, IActionSource.empty()) == count, "cell input");
        storage.persist();
        return stack;
    }

    private static void pattern(PatternProviderBlockEntity provider, int slot, AEItemKey in, AEItemKey out) {
        provider.getLogic().getPatternInv().setItemDirect(slot, PatternDetailsHelper.encodeProcessingPattern(
                new GenericStack[]{new GenericStack(in, 1)}, new GenericStack[]{new GenericStack(out, 1)}));
    }

    private static void setUp() {
        for (var id : List.of(CHARGE, PRINT, FREIGHT, STORAGE, RESCUE, ORDER)) denied(player, id);
        base = base.above();
        var level = player.serverLevel();
        for (int offset = 0; offset <= 12; offset++) place(base.east(offset).below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        place(base.east(6).below(), AEBlocks.CONTROLLER.block());
        place(base, AEBlocks.CHARGER.block());
        place(base.east(), AEBlocks.DRIVE.block());
        place(base.east(2), AEBlocks.IO_PORT.block());
        for (int offset = 3; offset <= 5; offset++) place(base.east(offset), AEBlocks.INSCRIBER.block());
        place(base.east(6), AEBlocks.WIRELESS_ACCESS_POINT.block());
        place(base.east(6).south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        place(base.east(6).south().below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        var cable = base.east(7);
        PartHelper.setPart(level, cable, null, player, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        bus = PartHelper.setPart(level, cable, Direction.UP, player, AEParts.EXPORT_BUS.asItem());
        bus.onPlacement(player);
        place(cable.above(), Blocks.CHEST);
        place(base.east(8), AEBlocks.CRAFTING_STORAGE_1K.block());
        place(base.east(9), AEBlocks.PATTERN_PROVIDER.block());
        place(base.east(11), AEBlocks.PATTERN_PROVIDER.block());
        place(base.east(9).above(), Blocks.CHEST);
        place(base.east(11).above(), Blocks.CHEST);
        place(base.east(4).south(2), Blocks.CHEST);
        place(base.east(5).south(2), Blocks.BRICKS);
        drive = (DriveBlockEntity) level.getBlockEntity(base.east());
        port = (IOPortBlockEntity) level.getBlockEntity(base.east(2));
        charger = (ChargerBlockEntity) level.getBlockEntity(base);
        logic = (InscriberBlockEntity) level.getBlockEntity(base.east(3));
        silicon = (InscriberBlockEntity) level.getBlockEntity(base.east(4));
        assembly = (InscriberBlockEntity) level.getBlockEntity(base.east(5));
        cpu = (CraftingBlockEntity) level.getBlockEntity(base.east(8));
        alternate = (PatternProviderBlockEntity) level.getBlockEntity(base.east(11));
        destination = (ChestBlockEntity) level.getBlockEntity(base.east(4).south(2));
        output = (ChestBlockEntity) level.getBlockEntity(cable.above());
        var provider = (PatternProviderBlockEntity) level.getBlockEntity(base.east(9));
        pattern(provider, 0, AEItemKey.of(Items.COBBLESTONE), AEItemKey.of(Items.STONE));
        pattern(provider, 1, AEItemKey.of(Items.STONE), AEItemKey.of(Items.SMOOTH_STONE));
        drive.getInternalInventory().setItemDirect(0, cell(AEItemKey.of(Items.COBBLESTONE), 160));
        port.getInternalInventory().setItemDirect(0, cell(AEItemKey.of(Items.BRICKS), 24));
        bus.getConfig().setStack(0, new GenericStack(AEItemKey.of(Items.COBBLESTONE), 1));
        logic.getInternalInventory().setItemDirect(0, AEItems.LOGIC_PROCESSOR_PRESS.stack());
        logic.getInternalInventory().setItemDirect(2, new ItemStack(Items.GOLD_INGOT));
        silicon.getInternalInventory().setItemDirect(0, AEItems.SILICON_PRESS.stack());
        player.teleportTo(3.5, base.getY(), 4.5);
        hands(new ItemStack(Items.COMPASS), ItemStack.EMPTY);
        charger.activate(player);
    }

    private static void survey() {
        var level = player.serverLevel();
        var crater = base.east(32);
        place(crater, AEBlocks.MYSTERIOUS_CUBE.block());
        place(crater.above(), AEBlocks.SKY_STONE_BLOCK.block());
        CompassService.notifyBlockChange(level, crater);
        var map = MapItem.create(level, 0, 0, (byte) 2, true, true);
        buy(CHARGE, 1);
        hands(AEItems.METEORITE_COMPASS.stack(), map);
        check(tap(base).contains("red marks") && map.getTag().getList("Decorations", 10).size() == 5, "bearing");
        check(tap(base).contains("already") && map.getTag().getList("Decorations", 10).size() == 5, "duplicate bearing");
        buy(CHARGE, 2);
        check(tap(base.south(16)).contains("40, 8"), "triangulation");
        buy(CHARGE, 3);
        hands(AEItems.METEORITE_COMPASS.stack(), ItemStack.EMPTY);
        check(tap(crater.above()).contains("skip"), "mark");
        hands(AEItems.METEORITE_COMPASS.stack(), map);
        String next = tap(base);
        var bearing = player.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG)
                .getCompound("auram.craters." + level.dimension().location() + ".bearing");
        check(next.contains("No unmarked") || next.contains("red marks") && bearing.contains("target")
                && bearing.getLong("target") != new net.minecraft.world.level.ChunkPos(crater).toLong(), "skip marked");
    }

    private static void freight() {
        var key = AEItemKey.of(Items.COBBLESTONE);
        var store = grid.getStorageService().getInventory();
        long stock = store.extract(key, 999, Actionable.SIMULATE, IActionSource.empty());
        check(stock > 64 && stock + output.countItem(Items.COBBLESTONE) == 160, "real exports " + stock);
        buy(FREIGHT, 1);
        hands(AEItems.NETWORK_TOOL.stack(), ItemStack.EMPTY);
        var pos = base.east(7);
        check(tap(pos).contains("Reserved 64"), "reserve");
        check(store.extract(key, 999, Actionable.SIMULATE, IActionSource.ofPlayer(player)) == stock - 64, "held stack");
        check(store.extract(key, 999, Actionable.SIMULATE, IActionSource.ofMachine(bus)) == stock, "export access");
        enabled(FREIGHT, false);
        check(store.extract(key, 999, Actionable.SIMULATE, IActionSource.empty()) == stock, "off");
        enabled(FREIGHT, true);
        tap(pos);
        buy(FREIGHT, 2);
        hands(AEItems.NETWORK_TOOL.stack(), new ItemStack(Items.REDSTONE_TORCH));
        check(tap(pos).contains("urgent"), "urgent");
        check(store.extract(key, 999, Actionable.SIMULATE, IActionSource.ofPlayer(visitor)) == stock - 64, "visitor");
        check(store.extract(key, 999, Actionable.SIMULATE, IActionSource.ofPlayer(player)) == stock, "borrow");
        tap(pos);
        buy(FREIGHT, 3);
        if (ModList.get().isLoaded("appbot")) ritual(pos, "appbot:mana", 32000, 1);
        if (ModList.get().isLoaded("arseng")) ritual(pos, "arseng:source", 64000, 2);
        bus.getConfig().setStack(0, null);
    }

    private static void ritual(BlockPos pos, String name, long amount, int slot) {
        var key = AEKeyTypes.get(NetworkingProgress.id(name)).loadKeyFromTag(new CompoundTag());
        var store = grid.getStorageService().getInventory();
        bus.getConfig().setStack(0, new GenericStack(key, 1));
        hands(AEItems.NETWORK_TOOL.stack(), ItemStack.EMPTY);
        check(tap(pos).contains("matching drive cell"), name + " requires its own cell");
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(NetworkingProgress.id(name + "_storage_cell_1k")));
        var cell = StorageCells.getCellInventory(stack, null);
        long total = amount + 8000;
        check(cell.insert(key, total, Actionable.MODULATE, IActionSource.empty()) == total, name + " deposit");
        cell.persist();
        drive.getInternalInventory().setItemDirect(slot, stack);
        check(tap(pos).contains("Reserved " + amount), name + " hold");
        check(store.extract(key, total, Actionable.MODULATE, IActionSource.empty()) == 8000, name + " surplus");
        check(store.extract(key, total, Actionable.MODULATE, IActionSource.ofPlayer(visitor)) == 0, name + " protected");
        check(store.extract(key, total, Actionable.MODULATE, IActionSource.ofMachine(bus)) == amount, name + " delivery");
        check(store.extract(key, total, Actionable.SIMULATE, IActionSource.empty()) == 0, name + " empty");
        if (PriorityFreight.reserved(grid)) tap(pos);
    }

    private static void transfer() {
        var key = AEItemKey.of(Items.BRICKS);
        var from = cell(key, 30);
        var inv = StorageCells.getCellInventory(from, null);
        inv.insert(AEItemKey.of(Items.DIRT), 7, Actionable.MODULATE, IActionSource.empty());
        inv.persist();
        var spare = cell(AEItemKey.of(Items.GOLD_INGOT), 8128);
        hands(from, spare);
        buy(STORAGE, 1);
        check(tap(port.getBlockPos()).contains("Fits: 0") && ItemStack.matches(player.getMainHandItem(), from), "preview");
        buy(STORAGE, 2);
        spare = AEItems.ITEM_CELL_1K.stack();
        AEItems.ITEM_CELL_1K.asItem().getConfigInventory(spare).setStack(0, new GenericStack(key, 1));
        hands(from, spare);
        check(tap(port.getBlockPos()).contains("Moved: 30"), "partition");
        check(StorageCells.getCellInventory(player.getOffhandItem(), null).getAvailableStacks().get(key) == 30
                && StorageCells.getCellInventory(player.getMainHandItem(), null).getAvailableStacks().get(AEItemKey.of(Items.DIRT)) == 7, "cell stock");
        buy(STORAGE, 3);
    }

    private static void order() throws IOException {
        var stack = AEItems.WIRELESS_TERMINAL.stack();
        var terminal = AEItems.WIRELESS_TERMINAL.asItem();
        terminal.injectAEPower(stack, 10000, Actionable.MODULATE);
        WirelessTerminalItem.LINKABLE_HANDLER.link(stack, GlobalPos.of(player.level().dimension(), base.east(6)));
        hands(stack, ItemStack.EMPTY);
        player.teleportTo(8.5, base.getY(), 4.5);
        check(terminal.openFromInventory(player, player.getInventory().selected), "wireless session");
        player.containerMenu.broadcastChanges();
        player.closeContainer();
        buy(ORDER, 1);
        var site = base.east(5).south(2);
        tap(site);
        WorkOrder.tick(player);
        check(player.getInventory().countItem(Items.BRICKS) == 1, "order to inventory");
        buy(ORDER, 2);
        tap(destination.getBlockPos());
        hands(stack, new ItemStack(Items.BRICKS, 8));
        tap(site);
        WorkOrder.tick(player);
        check(destination.countItem(Items.BRICKS) == 8, "chest delivery");
        if (ModList.get().isLoaded("create")) {
            bridge(stack, site);
        } else buy(ORDER, 3);
    }

    private static void bridge(ItemStack stack, BlockPos site) throws IOException {
        var level = player.serverLevel();
        var sample = site.south(4);
        var anchor = site.south(7);
        var station = base.east(4).north(2);
        place(sample, Blocks.BRICKS);
        place(sample.east(), Blocks.COBBLESTONE);
        place(sample.east(2), Blocks.BRICKS);
        var template = new StructureTemplate();
        template.fillFromWorld(level, sample, new Vec3i(3, 1, 1), false, Blocks.AIR);
        var directory = Files.createDirectories(CreatePaths.UPLOADED_SCHEMATICS_DIR.resolve("Networking"));
        var file = directory.resolve("bridge-" + player.getUUID() + ".nbt");
        try {
            NbtIo.writeCompressed(template.save(new CompoundTag()), file.toFile());
            var plan = SchematicItem.create(level, file.getFileName().toString(), "Networking");
            plan.getOrCreateTag().putBoolean("Deployed", true);
            plan.getOrCreateTag().put("Anchor", NbtUtils.writeBlockPos(anchor));
            place(site, BuiltInRegistries.BLOCK.get(NetworkingProgress.id("create:schematicannon")));
            var cannon = (SchematicannonBlockEntity) level.getBlockEntity(site);
            place(station, Blocks.CHEST);
            var cargo = (ChestBlockEntity) level.getBlockEntity(station);
            var bricks = destination.removeItem(0, 8);
            cargo.setItem(0, bricks.split(1));
            player.getInventory().add(bricks);
            cannon.inventory.setStackInSlot(4, new ItemStack(Items.GUNPOWDER));
            cannon.inventory.setStackInSlot(0, plan);
            cannon.state = SchematicannonBlockEntity.State.RUNNING;
            cannon.tick();
            check(cannon.printer.isLoaded() && cannon.checklist.required.size() == 2, "bridge checklist " + cannon.statusMsg);
            hands(stack, ItemStack.EMPTY);
            tap(station);
            hands(stack, new ItemStack(Items.PAPER));
            check(tap(site).contains("Ordering this plan"), "station supply");
            WorkOrder.tick(player);
            check(cargo.countItem(Items.BRICKS) == 2 && cargo.countItem(Items.COBBLESTONE) == 1, "exact station load");
            var freight = cargo.removeItem(0, 2);
            WorkOrder.tick(player);
            check(freight.getCount() == 2 && cargo.countItem(Items.BRICKS) == 0, "no second station load");
            buy(ORDER, 3);
            hands(stack, ItemStack.EMPTY);
            check(tap(site).contains("next to"), "remote chest is not cannon inventory");
            tap(destination.getBlockPos());
            cannon.state = SchematicannonBlockEntity.State.RUNNING;
            cannon.tick();
            check(cannon.missingItem != null && cannon.missingItem.is(Items.BRICKS), "cannon waiting " + cannon.statusMsg);
            check(tap(site).contains("Supplying") && destination.countItem(Items.BRICKS) == 1, "cannon delivery");
            var inTransit = destination.removeItem(0, 1);
            for (int attempt = 0; attempt < 3; attempt++) {
                cannon.tick();
                WorkOrder.tick(player);
                check(destination.isEmpty(), "no repeated debit for one pending shot");
            }
            destination.setItem(0, inTransit);
            for (int tick = 0; tick < 150; tick++) {
                cannon.tick();
                WorkOrder.tick(player);
            }
            check(level.getBlockState(anchor).is(Blocks.BRICKS) && level.getBlockState(anchor.east()).is(Blocks.COBBLESTONE)
                    && level.getBlockState(anchor.east(2)).is(Blocks.BRICKS) && destination.isEmpty()
                    && cannon.remainingFuel == cannon.getShotsPerGunpowder() - 3, "paid bridge " + cannon.statusMsg);
            LogUtils.getLogger().info("T01 native bridge: station load 2 + 1, no repeated debit, three paid shots landed");
            hands(stack, new ItemStack(Items.STICK));
            tap(site);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static void calculate(AEItemKey key) {
        LogUtils.getLogger().info("T01 craft {} patterns {} inputs {}", key, grid.getCraftingService().getCraftingFor(key),
                grid.getStorageService().getCachedInventory().get(AEItemKey.of(Items.COBBLESTONE)));
        plan = grid.getCraftingService().beginCraftingCalculation(player.level(), () -> IActionSource.ofPlayer(player, drive), key, 1,
                CalculationStrategy.REPORT_MISSING_ITEMS);
    }

    private static void run(MinecraftServer server) throws Exception {
        var stone = AEItemKey.of(Items.STONE);
        var smooth = AEItemKey.of(Items.SMOOTH_STONE);
        if (ticks == 112) {
            grid = drive.getMainNode().getGrid();
            LogUtils.getLogger().info("T01 bus {} owner {} moved {} active: {} port {} cpu {} receipts {}", bus.getConfig().getKey(0),
                    NetworkingProgress.owner(bus.getMainNode().getNode()), output.countItem(Items.COBBLESTONE), bus.getMainNode().isActive(),
                    port.getMainNode().isActive(), cpu.getMainNode().isActive(), player.getPersistentData().getCompound("PlayerPersisted").getCompound("auram.networking"));
            check(drive.getMainNode().isActive() && cpu.getMainNode().getGrid() == grid && port.getMainNode().isActive(), "grid");
            freight();
            transfer();
            order();
            check(AuramAdapt.profile(player).unlearn(ORDER, 0, LearnOptions.paying()).succeeded(), "release order");
            var provider = (PatternProviderBlockEntity) player.level().getBlockEntity(base.east(9));
            LogUtils.getLogger().info("T01 provider active {} patterns {}", provider.getMainNode().isActive(), provider.getLogic().getAvailablePatterns());
            provider.getLogic().updatePatterns();
        }
        if (ticks == 125) {
            calculate(stone);
            phase = 1;
        }
        if (phase == 0) return;
        if (plan != null && plan.isDone()) {
            var result = grid.getCraftingService().submitJob(plan.get(), null, null, true, IActionSource.ofPlayer(player));
            check(result.successful(), "job " + result.errorCode() + " missing: " + plan.get().missingItems().keySet());
            plan = null;
        }
        var crafting = cpu.getCluster().craftingLogic;
        if (phase == 1 && crafting.getWaitingFor(stone) == 1) {
            crafting.insert(stone, 1, Actionable.MODULATE);
            buy(RESCUE, 1);
            calculate(smooth);
            phase = 2;
        } else if (phase == 2 && crafting.getWaitingFor(stone) == 1) {
            hands(AEItems.NETWORK_TOOL.stack(), ItemStack.EMPTY);
            check(tap(cpu.getBlockPos()).contains("Waiting for 1 Stone"), "stalled job");
            buy(RESCUE, 2);
            hands(AEItems.NETWORK_TOOL.stack(), new ItemStack(Items.STONE, 3));
            check(tap(cpu.getBlockPos()).contains("Supplied 1") && player.getOffhandItem().getCount() == 2, "supply");
            buy(RESCUE, 3);
            pattern(alternate, 0, stone, smooth);
            hands(AEItems.NETWORK_TOOL.stack(), ItemStack.EMPTY);
            tap(cpu.getBlockPos());
            hands(AEItems.NETWORK_TOOL.stack(), new ItemStack(Items.STICK));
            check(tap(alternate.getBlockPos()).contains("Pending"), "route");
            phase = 3;
        } else if (phase == 3 && crafting.getWaitingFor(smooth) == 1) {
            var chest = (ChestBlockEntity) player.level().getBlockEntity(alternate.getBlockPos().above());
            check(chest.countItem(Items.STONE) == 1, "provider received part");
            crafting.insert(smooth, 1, Actionable.MODULATE);
            check(AuramAdapt.profile(player).unlearn(RESCUE, 0, LearnOptions.paying()).succeeded(), "release rescue");
            var store = grid.getStorageService().getInventory();
            store.insert(stone, 10, Actionable.MODULATE, IActionSource.empty());
            bus.getConfig().setStack(0, new GenericStack(stone, 1));
            for (int slot = 0; slot < output.getContainerSize(); slot++) output.setItem(slot, new ItemStack(Items.DIRT, 64));
            hands(AEItems.NETWORK_TOOL.stack(), new ItemStack(Items.REDSTONE_TORCH));
            tap(base.east(7));
            check(store.extract(stone, 1, Actionable.MODULATE, IActionSource.ofPlayer(player)) == 1, "urgent withdrawal");
            phase = 6;
        } else if (phase == 6 && crafting.getWaitingFor(stone) == 1) {
            crafting.insert(stone, 1, Actionable.MODULATE);
            check(AuramAdapt.profile(player).unlearn(FREIGHT, 0, LearnOptions.paying()).succeeded(), "release freight");
            phase = 4;
        } else if (phase == 4 && !logic.getInternalInventory().getStackInSlot(3).isEmpty() && !logic.isSmash()
                && AEItems.METEORITE_COMPASS.isSameAs(charger.getInternalInventory().getStackInSlot(0))) {
            survey();
            logic.getInternalInventory().extractItem(3, 1, false);
            for (var key : List.of(AEItemKey.of(Items.GOLD_INGOT), AEItemKey.of(AEItems.SILICON.asItem()), AEItemKey.of(Items.REDSTONE))) {
                grid.getStorageService().getInventory().insert(key, 4, Actionable.MODULATE, IActionSource.empty());
            }
            hands(AEItems.NETWORK_TOOL.stack(), AEItems.LOGIC_PROCESSOR_PRESS.stack());
            buy(PRINT, 1);
            check(tap(logic.getBlockPos()).contains("Missing"), "missing prints");
            buy(PRINT, 2);
            check(tap(logic.getBlockPos()).contains("Sent to press") && !silicon.getInternalInventory().getStackInSlot(2).isEmpty(), "dispatch");
            buy(PRINT, 3);
            tap(logic.getBlockPos());
            phase = 5;
        } else if (phase == 5 && AEItems.LOGIC_PROCESSOR.isSameAs(assembly.getInternalInventory().getStackInSlot(3))) {
            hands(AEItems.NETWORK_TOOL.stack(), AEItems.ITEM_CELL_1K.stack());
            tap(drive.getBlockPos());
            check(drive.getOriginalCellInventory(0).getAvailableStacks().isEmpty() && drive.getMainNode().isActive(), "drive online");
            for (var id : List.of(CHARGE, PRINT, FREIGHT, STORAGE, RESCUE, ORDER)) denied(visitor, id);
            LogUtils.getLogger().info("T01 PASS: AE grid, personal gates, 18 purchases, compass, print, freight, cells, CPU, wireless");
            server.halt(false);
        }
        if (ticks % 100 == 0) LogUtils.getLogger().info("T01 phase {} waiting {} / {}", phase, crafting.getWaitingFor(stone), crafting.getWaitingFor(smooth));
    }

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testNetworking") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testNetworking") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Networking");
                    visitor = join(server, "Neighbor");
                    base = new BlockPos(3, player.blockPosition().getY(), 6);
                }
                case 35 -> {
                    for (var actor : List.of(player, visitor)) {
                        var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
                        AuramSkills.assign(actor, NetworkingProgress.SKILL);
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
            LogUtils.getLogger().error("T01 FAIL at tick " + ticks, error);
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

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("T01 gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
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
        LogUtils.getLogger().info("T01 tap {}: {}", pos, messages);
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
