package art.arcane.auramtechprogression.compat.accounting;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.contraptions.actors.psi.PortableItemInterfaceBlockEntity;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.tom.storagemod.block.AbstractStorageTerminalBlock;
import com.tom.storagemod.block.InventoryCableConnectorBlock;
import com.tom.storagemod.block.InventoryCableBlock;
import com.tom.storagemod.block.LevelEmitterBlock;
import com.tom.storagemod.gui.LevelEmitterMenu;
import com.tom.storagemod.gui.StorageTerminalMenu;
import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import com.tom.storagemod.tile.FilteredInventoryCableConnectorBlockEntity;
import com.tom.storagemod.tile.InventoryConnectorBlockEntity;
import com.tom.storagemod.tile.LevelEmitterBlockEntity;
import com.tom.storagemod.tile.StorageTerminalBlockEntity;
import com.tom.storagemod.util.SimpleItemFilter;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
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

import static art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class AccountingFixture {
    private static final BlockPos BASE = TechPlaytest.site("Accounting");
    private static final Id SKILL = Id.parse("auram:accounting");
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
        if (!TechPlaytest.active("Accounting", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Accounting");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            AccountingProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            exercise();
            TechPlaytest.finish("Accounting", null);
            LogUtils.getLogger().info("ACCOUNTING PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("ACCOUNTING FAIL", failure);
            TechPlaytest.finish("Accounting", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("ACCOUNTING OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(AccountingProgress.has(player, perk.proof) && !AccountingProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && AccountingAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> AccountingAdaptations.rank(player, perk), stock);
    }

    private static InventoryConnectorBlockEntity network;
    private static StorageTerminalBlockEntity desk;
    private static ChestBlockEntity stock;
    private static BarrelBlockEntity crate;
    private static BasicInventoryHopperBlockEntity hopper;
    private static AccountingField field;

    private static void time(int remainder) {
        long now = level.getGameTime();
        level.getServer().getWorldData().overworldData().setGameTime(now - now % 20 + 20 + remainder);
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(name.contains(":") ? name : "toms_storage:ts." + name)).defaultBlockState();
    }

    private static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("toms_storage:ts." + name)));
    }

    private static ItemStack iron(int count) { return new ItemStack(Items.IRON_INGOT, count); }

    private static void use(BlockPos pos, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, hit);
    }

    private static void exercise() {
        level.setBlockAndUpdate(BASE, block("inventory_connector"));
        level.setBlockAndUpdate(BASE.west(), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(BASE.north(), block("storage_terminal").setValue(AbstractStorageTerminalBlock.FACING, Direction.SOUTH)
                .setValue(AbstractStorageTerminalBlock.TERMINAL_POS, AbstractStorageTerminalBlock.TerminalPos.CENTER));
        level.setBlockAndUpdate(BASE.east(2), Blocks.BARREL.defaultBlockState());
        network = (InventoryConnectorBlockEntity) level.getBlockEntity(BASE);
        desk = (StorageTerminalBlockEntity) level.getBlockEntity(BASE.north());
        stock = (ChestBlockEntity) level.getBlockEntity(BASE.west());
        crate = (BarrelBlockEntity) level.getBlockEntity(BASE.east(2));
        time(0);
        network.updateServer();
        desk.getStacks();
        desk.updateServer();
        field = AccountingField.session(player);
        check(network.getUsage().getA() == 27, "actual chest on network");
        deposits();
        survey();
        packing();
        signals();
        wireless();
        dock();
        disconnect();
    }

    private static void deposits() {
        var menu = new StorageTerminalMenu(1, player.getInventory(), desk);
        stock.setItem(0, iron(59));
        unlock(Perk.POST, () -> {
            int initial = stock.countItem(Items.IRON_INGOT);
            menu.setCarried(iron(1));
            menu.onInteract(null, StorageTerminalMenu.SlotAction.PULL_OR_PUSH_STACK, false);
            return menu.getCarried().isEmpty() && stock.countItem(Items.IRON_INGOT) == initial + 1 && field.receipt == null;
        });
        player.getInventory().setItem(9, iron(7));
        menu.quickMoveStack(player, 0);
        check(field.receipt != null && field.receipt.stock().getCount() == 7 && stock.countItem(Items.IRON_INGOT) == 69,
                "split shift deposit: " + stock.countItem(Items.IRON_INGOT) + " at " + player.position() + " " + MESSAGES);
        message("Posted 7 Iron Ingot: 2 at " + BASE.west().toShortString());
        field.deliver(player, desk);
        check(stock.countItem(Items.IRON_INGOT) == 69, "cannot undo yet");
        learn(Perk.POST, 2);
        stock.removeItem(1, 1);
        field.deliver(player, desk);
        check(stock.countItem(Items.IRON_INGOT) == 68, "stale slot rejects whole undo");
        stock.setItem(1, iron(5));
        field.deliver(player, desk);
        field.deliver(player, desk);
        check(stock.countItem(Items.IRON_INGOT) == 62 && player.getInventory().countItem(Items.IRON_INGOT) == 7, "one exact undo");
        learn(Perk.POST, 3);
        menu.setCarried(iron(9));
        menu.onInteract(null, StorageTerminalMenu.SlotAction.PULL_OR_PUSH_STACK, false);
        for (int slot = 0; slot < 27; slot++) crate.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        field.deliver(player, crate);
        check(stock.countItem(Items.IRON_INGOT) == 71 && field.receipt != null, "full delivery leaves stock");
        crate.clearContent();
        field.deliver(player, crate);
        check(stock.countItem(Items.IRON_INGOT) == 62 && crate.countItem(Items.IRON_INGOT) == 9 && field.receipt == null, "receipt delivery to barrel");
        crate.clearContent();
    }

    private static void survey() {
        use(BASE, ItemStack.EMPTY);
        unlock(Perk.SURVEY, () -> {
            MESSAGES.clear();
            field.survey.scan(player, network, iron(1), false);
            return MESSAGES.isEmpty() && stock.countItem(Items.IRON_INGOT) == 62;
        });
        field.survey.scan(player, network, iron(1), false);
        message("62 available, 26 free slots");
        learn(Perk.SURVEY, 2);
        var end = BASE.south();
        level.setBlockAndUpdate(end.south(), Blocks.BARREL.defaultBlockState());
        var stranded = (BarrelBlockEntity) level.getBlockEntity(end.south());
        stranded.setItem(0, iron(5));
        level.setBlockAndUpdate(end, block("inventory_cable_connector_filtered").setValue(InventoryCableConnectorBlock.FACING, Direction.SOUTH)
                .setValue(InventoryCableBlock.DIR_TO_PROPERTY[Direction.NORTH.ordinal()], true));
        var filter = (FilteredInventoryCableConnectorBlockEntity) level.getBlockEntity(end);
        field.survey.scan(player, network, iron(1), false);
        message("5 off network at " + end.south().toShortString());
        filter.getFilter().setItem(0, new ItemStack(Items.GOLD_INGOT));
        time(19);
        filter.updateServer();
        time(0);
        network.updateServer();
        field.survey.scan(player, network, iron(1), false);
        message("5 filtered at " + end.south().toShortString());
        learn(Perk.SURVEY, 3);
        field.survey.mark(player, stock);
        field.survey.scan(player, network, iron(1), true);
        field.survey.tick(player);
        check(stranded.countItem(Items.IRON_INGOT) == 5, "filter blocks queued transfer");
        filter.getFilter().setItem(0, iron(1));
        time(19);
        filter.updateServer();
        time(0);
        network.updateServer();
        field.survey.tick(player);
        field.survey.tick(player);
        check(stranded.isEmpty() && stock.countItem(Items.IRON_INGOT) == 67, "opened route moved five once");
        level.removeBlock(end, false);
        time(0);
        network.updateServer();
    }

    private static void ticks(int amount) {
        time(1);
        for (int tick = 0; tick < amount; tick++) hopper.updateServer();
    }

    private static void packing() {
        level.setBlockAndUpdate(BASE.east(), block("inventory_hopper_basic").setValue(InventoryCableConnectorBlock.FACING, Direction.EAST));
        hopper = (BasicInventoryHopperBlockEntity) level.getBlockEntity(BASE.east());
        var filter = item("item_filter");
        var rules = new SimpleItemFilter(filter);
        rules.setAllowList(true);
        rules.getContainer().setItem(0, iron(1));
        rules.getContainer().setItem(1, new ItemStack(Items.GOLD_INGOT));
        rules.flush();
        use(BASE.east(), filter);
        check(AccountingProgress.operator(hopper) == player, "configured hopper");
        ticks(1);
        check(crate.countItem(Items.IRON_INGOT) == 1, "native hopper receipt");
        unlock(Perk.CLERK, () -> {
            MESSAGES.clear();
            field.add(player, hopper, iron(3));
            return MESSAGES.isEmpty() && crate.countItem(Items.IRON_INGOT) == 1;
        });
        stock.setItem(2, new ItemStack(Items.GOLD_INGOT, 4));
        field.add(player, hopper, iron(3));
        field.add(player, hopper, new ItemStack(Items.GOLD_INGOT, 2));
        field.pack(player, hopper, false);
        ticks(10);
        check(crate.countItem(Items.IRON_INGOT) == 1, "original cooldown");
        ticks(100);
        check(crate.countItem(Items.IRON_INGOT) == 4 && crate.countItem(Items.GOLD_INGOT) == 2 && stock.countItem(Items.GOLD_INGOT) == 2, "pack two lines then hold");
        learn(Perk.CLERK, 2);
        field.add(player, hopper, iron(6));
        field.pack(player, hopper, true);
        ticks(60);
        check(crate.countItem(Items.IRON_INGOT) == 6 && stock.countItem(Items.IRON_INGOT) == 61, "fill just two missing");
    }

    private static void signals() {
        var pos = BASE.east(3);
        level.setBlockAndUpdate(pos, block("level_emitter").setValue(LevelEmitterBlock.FACING, Direction.EAST));
        var emitter = (LevelEmitterBlockEntity) level.getBlockEntity(pos);
        emitter.setFilter(iron(1));
        var settings = new CompoundTag();
        settings.putInt("count", 4);
        settings.putBoolean("lessThan", true);
        new LevelEmitterMenu(3, player.getInventory(), emitter).receive(settings);
        check(AccountingProgress.operator(emitter) == player, "emitter configured");
        emitter = (LevelEmitterBlockEntity) reload(emitter);
        check(AccountingProgress.operator(emitter) == player && emitter.getCount() == 4, "emitter operator survives reload");
        crate.clearContent();
        time(1);
        emitter.updateServer();
        check(signal(emitter), "native shortage");
        var loaded = emitter;
        unlock(Perk.SIGNAL, () -> {
            StockBand.set(player, loaded, iron(7), false);
            return field.band == null && loaded.getCount() == 4 && signal(loaded);
        });
        StockBand.set(player, emitter, iron(7), false);
        crate.setItem(0, iron(5));
        check(signal(emitter), "holds above lower count");
        crate.setItem(0, iron(7));
        check(!signal(emitter), "turns off at high");
        crate.setItem(0, iron(4));
        check(!signal(emitter), "stays off through band");
        learn(Perk.SIGNAL, 2);
        var cart = new MinecartChest(level, pos.getX(), pos.getY(), pos.getZ() + 2);
        level.addFreshEntity(cart);
        check(!signal(emitter), "cart at platform");
        cart.setPos(Vec3.atCenterOf(pos.south(8)));
        crate.clearContent();
        check(!signal(emitter), "departure holds shortage");
        time(2);
        time(2);
        check(signal(emitter), "grace expires");
        cart.discard();
        learn(Perk.SIGNAL, 3);
        field.mark(player, hopper);
        StockBand.set(player, emitter, iron(7), true);
        check(signal(emitter), "refill requested");
        ticks(110);
        check(!signal(emitter) && crate.countItem(Items.IRON_INGOT) == 7, "refill to seven stops");
        crate.removeItem(0, 5);
        check(signal(emitter), "refill rearmed");
        ticks(110);
        check(!signal(emitter) && crate.countItem(Items.IRON_INGOT) == 7, "second refill exactly five");
        StockBand.set(player, emitter, ItemStack.EMPTY, false);
    }

    private static boolean signal(LevelEmitterBlockEntity emitter) {
        time(2);
        emitter.updateServer();
        return emitter.getBlockState().getValue(LevelEmitterBlock.POWERED);
    }

    private static void wireless() {
        var pos = desk.getBlockPos();
        var basic = item("wireless_terminal");
        player.setPos(Vec3.atBottomCenterOf(BASE.north(4)));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
        player.setOldPosAndRot();
        player.setItemInHand(InteractionHand.MAIN_HAND, basic);
        basic.use(level, player, InteractionHand.MAIN_HAND);
        check(player.containerMenu instanceof StorageTerminalMenu, "aimed terminal opened native menu");
        player.closeContainer();
        unlock(Perk.WATCH, () -> {
            field.watch.use(player, iron(11), false);
            return field.watch.status().isEmpty();
        });
        field.watch.use(player, iron(11), false);
        check(field.watch.status().contains("49"), "aimed terminal shows stock");
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(BASE.north(8)));
        player.setOldPosAndRot();
        field.watch.refresh(player);
        check(field.watch.status().contains("Out of range"), "aimed terminal loses sight");
        var wireless = item("adv_wireless_terminal");
        var tag = wireless.getOrCreateTag();
        tag.putInt("BindX", pos.getX());
        tag.putInt("BindY", pos.getY());
        tag.putInt("BindZ", pos.getZ());
        tag.putString("BindDim", level.dimension().location().toString());
        player.setItemInHand(InteractionHand.MAIN_HAND, wireless);
        wireless.use(level, player, InteractionHand.MAIN_HAND);
        check(player.containerMenu instanceof StorageTerminalMenu, "wireless opened native menu");
        player.closeContainer();
        field.watch.use(player, iron(11), false);
        check(field.watch.status().contains("49"), "live pin " + field.watch.status());
        stock.setItem(0, iron(10));
        stock.setItem(1, ItemStack.EMPTY);
        field.watch.refresh(player);
        check(field.watch.status().contains("10 LOW"), "low stock");
        learn(Perk.WATCH, 2);
        tag.putInt("BindX", pos.getX() + 1);
        field.watch.use(player, ItemStack.EMPTY, false);
        check(stock.countItem(Items.IRON_INGOT) == 10, "stale binding refused");
        tag.putInt("BindX", pos.getX());
        int before = player.getInventory().countItem(Items.IRON_INGOT);
        field.watch.use(player, ItemStack.EMPTY, false);
        check(stock.countItem(Items.IRON_INGOT) == 0 && player.getInventory().countItem(Items.IRON_INGOT) == before + 10, "pull without menu");
        learn(Perk.WATCH, 3);
        stock.setItem(0, iron(12));
        field.watch.use(player, ItemStack.EMPTY, true);
        ticks(80);
        check(crate.countItem(Items.IRON_INGOT) == 11 && stock.countItem(Items.IRON_INGOT) == 8, "wireless refill missing four");
    }

    private static void dock() {
        level.removeBlock(BASE.east(3), false);
        var pos = BASE.east(2);
        crate.clearContent();
        var carriage = new BearingContraption(false, Direction.UP);
        carriage.anchor = pos;
        carriage.bounds = new AABB(BlockPos.ZERO);
        var storage = carriage.getStorage();
        storage.addBlock(level, crate.getBlockState(), pos, BlockPos.ZERO, crate);
        storage.initialize();
        level.removeBlock(pos, false);
        var entity = OrientedContraptionEntity.create(level, carriage, Direction.EAST);
        entity.setPos(Vec3.atCenterOf(pos.south(2)));
        level.setBlockAndUpdate(pos, block("create:portable_storage_interface"));
        var dock = (PortableItemInterfaceBlockEntity) level.getBlockEntity(pos);
        field.add(player, hopper, iron(2));
        field.pack(player, hopper, false);
        ticks(40);
        check(stock.countItem(Items.IRON_INGOT) == 8, "no dock order at rank II");
        learn(Perk.CLERK, 3);
        field.pack(player, hopper, false);
        ticks(30);
        check(stock.countItem(Items.IRON_INGOT) == 8, "absent contraption");
        dock.startTransferringTo(carriage, 1);
        for (int tick = 0; tick < 10; tick++) { dock.keepAlive = 2; dock.tick(); }
        check(dock.canTransfer() && storage.getAllItems().getSlots() == 27, "docked mounted barrel");
        ticks(50);
        check(stock.countItem(Items.IRON_INGOT) == 6 && Stockroom.count(storage.getAllItems(), iron(1)) == 2, "exact dock delivery");
        hopper.setFilter(iron(1));
        check(!StockOrder.controlled(hopper), "reset to stock");
    }

    private static BlockEntity reload(BlockEntity tile) {
        var pos = tile.getBlockPos();
        var saved = tile.saveWithFullMetadata();
        level.removeBlockEntity(pos);
        var restored = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved);
        level.setBlockEntity(restored);
        return restored;
    }

    private static void disconnect() {
        var cable = block("inventory_cable").setValue(InventoryCableBlock.DIR_TO_PROPERTY[Direction.NORTH.ordinal()], true);
        var pos = BASE.south(2);
        level.setBlockAndUpdate(BASE.south(), cable);
        level.setBlockAndUpdate(pos, block("inventory_hopper_basic").setValue(InventoryCableConnectorBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(pos.south(), Blocks.BARREL.defaultBlockState());
        hopper = (BasicInventoryHopperBlockEntity) level.getBlockEntity(pos);
        crate = (BarrelBlockEntity) level.getBlockEntity(pos.south());
        use(pos, iron(1));
        field.add(player, hopper, iron(4));
        field.pack(player, hopper, false);
        ticks(1);
        check(crate.countItem(Items.IRON_INGOT) == 1, "first item through cable");
        time(2);
        level.removeBlock(BASE.south(), false);
        for (int tick = 0; tick < 17; tick++) hopper.updateServer();
        check(crate.countItem(Items.IRON_INGOT) == 1, "broken cable blocks cached source before refresh");
        level.setBlockAndUpdate(BASE.south(), cable);
        ticks(1);
        check(crate.countItem(Items.IRON_INGOT) == 2, "route repaired");
        field.order = null;
        hopper = (BasicInventoryHopperBlockEntity) reload(hopper);
        ticks(40);
        check(StockOrder.controlled(hopper) && AccountingProgress.operator(hopper) == player
                && crate.countItem(Items.IRON_INGOT) == 2, "orphaned order stays stopped across reload");
        hopper.setFilter(iron(1));
        ticks(1);
        check(crate.countItem(Items.IRON_INGOT) == 3, "reapply filter restores ordinary transfers");
    }
}
