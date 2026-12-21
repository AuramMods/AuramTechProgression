package art.arcane.auramtechprogression.compat.create.progression;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageCells;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.items.tools.powered.WirelessTerminalItem;
import appeng.me.helpers.IGridConnectedBlockEntity;
import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.items.IItemHandler;

import static art.arcane.auramtechprogression.compat.create.progression.RailheadIntegration.check;

final class BridgeOrder {
    private static final AEItemKey STONE = AEItemKey.of(Items.STONE);
    private static final Id ORDER = Id.parse("auram:networking/signal_reach");
    private static final Id NETWORKING = Id.parse("auram:networking");

    static void prepare(ServerPlayer operator, BlockPos cannon) {
        var access = cannon.east(4);
        place(operator, access.below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        place(operator, access.south().below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        place(operator, access.south(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        place(operator, access, AEBlocks.WIRELESS_ACCESS_POINT.block());
        place(operator, access.below().east(), AEBlocks.DRIVE.block());
        var drive = (DriveBlockEntity) operator.level().getBlockEntity(access.below().east());
        var stack = AEItems.ITEM_CELL_1K.stack();
        var cell = StorageCells.getCellInventory(stack, null);
        check(cell.insert(STONE, 15, Actionable.MODULATE, IActionSource.empty()) == 15, "stock bridge grid");
        cell.persist();
        drive.getInternalInventory().setItemDirect(0, stack);
    }

    private static void place(ServerPlayer operator, BlockPos pos, Block block) {
        operator.level().setBlockAndUpdate(pos, block.defaultBlockState());
        var device = (IGridConnectedBlockEntity) operator.level().getBlockEntity(pos);
        device.getMainNode().setOwningPlayer(operator);
    }

    static Runnable supply(ServerPlayer operator, BlockPos cannon, BlockPos station, IItemHandler cargo, Runnable awaitTrain) {
        var level = operator.serverLevel();
        var access = cannon.east(4);
        var drive = (DriveBlockEntity) level.getBlockEntity(access.below().east());
        var terminal = AEItems.WIRELESS_TERMINAL.asItem();
        var stack = AEItems.WIRELESS_TERMINAL.stack();
        terminal.injectAEPower(stack, 10000, Actionable.MODULATE);
        WirelessTerminalItem.LINKABLE_HANDLER.link(stack, GlobalPos.of(level.dimension(), access));
        operator.setItemInHand(InteractionHand.MAIN_HAND, stack);
        operator.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        var platform = cannon.north().west();
        level.setBlockAndUpdate(platform.below(), Blocks.STONE.defaultBlockState());
        operator.setDeltaMovement(Vec3.ZERO);
        operator.fallDistance = 0;
        operator.setPos(Vec3.atBottomCenterOf(platform));
        var profile = AuramAdapt.profile(operator);
        NetworkingProgress.discover(operator);
        profile.skill(NETWORKING).addKnowledge(10);
        TechPlaytest.locked(operator, NETWORKING, ORDER);
        check(terminal.openFromInventory(operator, operator.getInventory().selected), "bridge wireless session");
        operator.containerMenu.broadcastChanges();
        operator.closeContainer();
        level.setBlockAndUpdate(station, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) level.getBlockEntity(station);
        operator.setShiftKeyDown(true);
        double before = terminal.getAECurrentPower(stack);
        operator.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.PAPER));
        java.util.function.BooleanSupplier stock = () -> !MinecraftForge.EVENT_BUS.post(
                new LeftClickBlock(operator, cannon, Direction.UP, LeftClickBlock.Action.START))
                && chest.isEmpty() && terminal.getAECurrentPower(stack) == before
                && operator.getInventory().countItem(Items.STONE) == 0
                && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 15;
        TechPlaytest.off(operator, ORDER, stock.getAsBoolean());
        long knowledge = profile.skill(NETWORKING).knowledge();
        int power = profile.power();
        check(profile.learn(ORDER, 1, LearnOptions.paying().quietly()).succeeded()
                && profile.skill(NETWORKING).knowledge() == knowledge - 3 && Math.abs(profile.power() - power) == 1,
                "dispatcher pays for Work Order I");
        TechPlaytest.checkLearned(operator, ORDER, () -> NetworkingAdaptations.benefit(operator, NetworkingAdaptations.Perk.REACH), stock);
        tap(operator, cannon);
        retry(operator);
        check(chest.isEmpty() && operator.getInventory().countItem(Items.STONE) == 3
                && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 12
                && terminal.getAECurrentPower(stack) == before - 1, "Work Order I delivers three to the dispatcher once");
        operator.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        power = profile.power();
        check(profile.learn(ORDER, 2, LearnOptions.paying().quietly()).succeeded()
                && profile.skill(NETWORKING).knowledge() == knowledge - 6 && profile.power() == power,
                "dispatcher earns Work Order II");
        tap(operator, station);
        operator.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.PAPER));
        double drained = terminal.extractAEPower(stack, before, Actionable.MODULATE);
        tap(operator, cannon);
        check(chest.isEmpty() && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 12, "empty terminal cannot debit the plan");
        terminal.injectAEPower(stack, drained, Actionable.MODULATE);
        double charge = terminal.getAECurrentPower(stack);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(Items.DIRT, 64));
        tap(operator, cannon);
        operator.setShiftKeyDown(false);
        retry(operator);
        check(operator.blockPosition().equals(platform) && chest.countItem(Items.STONE) == 0 && chest.countItem(Items.DIRT) == chest.getContainerSize() * 64
                && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 12 && terminal.getAECurrentPower(stack) == charge,
                "full station leaves the order pending without a debit");
        chest.clearContent();
        retry(operator);
        check(chest.countItem(Items.STONE) == 3 && terminal.getAECurrentPower(stack) == charge - 1,
                "Work Order debits wireless power and delivers the exact bridge checklist: " + chest.countItem(Items.STONE)
                        + " stone, " + charge + " -> " + terminal.getAECurrentPower(stack) + " at " + operator.position());
        double paid = terminal.getAECurrentPower(stack);
        for (int interval = 0; interval < 3; interval++) retry(operator);
        check(chest.countItem(Items.STONE) == 3 && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 9
                && terminal.getAECurrentPower(stack) == paid,
                "undelivered station stock stays single while the train is away");
        awaitTrain.run();
        check(cargo.insertItem(0, chest.getItem(0).copy(), true).isEmpty() && cargo.getStackInSlot(0).isEmpty()
                && cargo.insertItem(0, chest.removeItem(0, 3), false).isEmpty() && cargo.getStackInSlot(0).getCount() == 3,
                "station load fits in the mounted barrel");
        retry(operator);
        check(chest.isEmpty() && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 9
                && terminal.getAECurrentPower(stack) == paid,
                "emptying the station chest does not order a second bridge");
        return () -> {
            retry(operator);
            check(chest.isEmpty() && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 9
                    && terminal.getAECurrentPower(stack) == paid, "broken route cannot debit the ME cell or terminal again");
        };
    }

    static void follow(ServerPlayer operator, SchematicannonBlockEntity machine, BlockPos target) {
        var level = operator.serverLevel();
        var cannon = machine.getBlockPos();
        var drive = (DriveBlockEntity) level.getBlockEntity(cannon.east(5).below());
        var stack = operator.getMainHandItem();
        var terminal = (WirelessTerminalItem) stack.getItem();
        var profile = AuramAdapt.profile(operator);
        long knowledge = profile.skill(NETWORKING).knowledge();
        int power = profile.power();
        check(profile.learn(ORDER, 3, LearnOptions.paying().quietly()).succeeded()
                && profile.skill(NETWORKING).knowledge() == knowledge - 4 && profile.power() == power,
                "dispatcher pays for Work Order III");
        operator.setShiftKeyDown(true);
        operator.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        double charge = terminal.getAECurrentPower(stack);
        int fuel = machine.remainingFuel;
        for (int tick = 0; tick < 40 && machine.missingItem == null; tick++) machine.tick();
        check(machine.missingItem != null && machine.missingItem.is(Items.STONE), "next shot needs stone");
        tap(operator, cannon);
        retry(operator);
        check(terminal.getAECurrentPower(stack) == charge && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 9,
                "remote station cannot supply follow mode");
        var destination = cannon.east();
        level.setBlockAndUpdate(destination, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) level.getBlockEntity(destination);
        machine.findInventories();
        tap(operator, destination);
        tap(operator, cannon);
        operator.setShiftKeyDown(false);
        for (int shot = 1; shot <= 2; shot++) {
            retry(operator);
            retry(operator);
            check(chest.countItem(Items.STONE) == 1 && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 9 - shot
                    && terminal.getAECurrentPower(stack) == charge - shot, "Work Order III pays once for shot " + shot);
            for (int tick = 0; tick < 80; tick++) machine.tick();
            check(chest.isEmpty() && level.getBlockState(target.east(shot - 1)).is(Blocks.STONE)
                    && fuel - machine.remainingFuel == shot, "native cannon spent shot " + shot);
        }
        retry(operator);
        check(chest.isEmpty() && machine.inventory.getStackInSlot(0).isEmpty() && terminal.getAECurrentPower(stack) == charge - 2
                && drive.getOriginalCellInventory(0).getAvailableStacks().get(STONE) == 7, "finished plan stops follow mode");
    }

    private static void retry(ServerPlayer operator) {
        for (int tick = 0; tick < 10; tick++) {
            operator.tickCount++;
            operator.doTick();
        }
    }

    private static void tap(ServerPlayer operator, BlockPos pos) {
        check(MinecraftForge.EVENT_BUS.post(new LeftClickBlock(operator, pos, Direction.UP, LeftClickBlock.Action.START)),
                "Work Order accepts " + pos);
    }
}
