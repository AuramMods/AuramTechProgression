package art.arcane.auramtechprogression.compat.quantum;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import art.arcane.auramtechprogression.mixin.quantum.ComputerAccess;
import art.arcane.auramtechprogression.mixin.quantum.ObservationAccess;
import com.acikek.qcraft.block.qblock.QBlock;
import com.acikek.qcraft.block.qblock.QBlockItem;
import com.acikek.qcraft.block.quantum_computer.QuantumComputer;
import com.acikek.qcraft.block.quantum_computer.QuantumComputerBlockEntity;
import com.acikek.qcraft.recipe.CoolantCellRefillRecipe;
import com.acikek.qcraft.recipe.EntangledPairRecipe;
import com.acikek.qcraft.recipe.QBlockRecipe;
import com.acikek.qcraft.world.state.QBlockData;
import com.acikek.qcraft.world.state.QuantumComputerData;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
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

import static art.arcane.auramtechprogression.compat.quantum.QuantumAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class QuantumFixture {
    private static final BlockPos BASE = TechPlaytest.site("Quantum");
    private static final Id SKILL = Id.parse("auram:quantum");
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
        if (!TechPlaytest.active("Quantum", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Quantum");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            QuantumProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            exercise();
            TechPlaytest.finish("Quantum", null);
            LogUtils.getLogger().info("QUANTUM PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("QUANTUM FAIL", failure);
            TechPlaytest.finish("Quantum", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("QUANTUM OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(QuantumProgress.qualifies(player, perk.proof) && !QuantumProgress.qualifies(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && QuantumAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> QuantumAdaptations.rank(player, perk), stock);
    }

    private static ItemStack item(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.get(QuantumProgress.id(path)));
    }

    private static void use(BlockPos pos, Item tool) {
        check(tryUse(pos, tool), "used " + tool);
    }

    private static void unlockControl(Perk perk, BlockPos pos, Item tool) {
        unlock(perk, () -> {
            MESSAGES.clear();
            return !tryUse(pos, tool) && MESSAGES.isEmpty()
                    && player.getMainHandItem().is(tool) && player.getOffhandItem().getCount() == 1;
        });
    }

    private static boolean tryUse(BlockPos pos, Item tool) {
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.OFF_HAND, item("observation_essence"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
        MESSAGES.clear();
        return TechPlaytest.sneakUse(player, pos, Direction.NORTH);
    }

    private static ItemStack craft(TransientCraftingContainer grid, CraftingRecipe recipe) {
        check(recipe.matches(grid, level), "native recipe " + recipe.getId());
        var output = recipe.assemble(grid, level.registryAccess());
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player, output, grid));
        grid.clearContent();
        return output;
    }

    private static void place(BlockPos pos, ItemStack block) {
        level.setBlockAndUpdate(pos, QBlock.Type.OBSERVER_DEPENDENT.resolveInert().defaultBlockState());
        QBlockData.get(level).add(QBlock.Type.OBSERVER_DEPENDENT, pos, block);
    }

    private static void exercise() {
        var ore = BASE.east();
        level.setBlockAndUpdate(ore, BuiltInRegistries.BLOCK.get(QuantumProgress.id("quantum_ore")).defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        check(player.gameMode.destroyBlock(ore), "mine quantum ore");
        var grid = new TransientCraftingContainer(player.inventoryMenu, 3, 3);
        grid.setItem(4, item("observation_essence"));
        grid.setItem(QBlock.Face.NORTH.slot, new ItemStack(Items.STONE));
        var single = craft(grid, new QBlockRecipe(QuantumProgress.id("faces"), CraftingBookCategory.MISC));
        grid.setItem(3, single.copy());
        grid.setItem(4, item("entanglement_essence"));
        grid.setItem(5, single.copy());
        var pair = craft(grid, new EntangledPairRecipe(QuantumProgress.id("pair"), CraftingBookCategory.MISC));
        var here = BASE.south();
        place(here, pair);
        place(here.east(2), pair);
        var data = QBlockData.get(level);
        var block = data.locations.get(here).orElseThrow();
        player.setYRot(180);
        neighbor.setYRot(180);
        TechPlaytest.unbindCompass(player);
        unlockControl(Perk.MINE, BASE.below(), Items.COMPASS);
        use(BASE.below(), Items.COMPASS);
        message("minecraft:stone");
        learn(Perk.MINE, 2);
        use(here, Items.PAPER);
        message("Watch ");
        learn(Perk.MINE, 3);
        use(BASE.below(), Items.MAP);
        message("Walk to");
        unlockControl(Perk.IMPRINT, here, Items.BOOK);
        use(here, Items.BOOK);
        message("minecraft:stone");
        check(data.isUnobserved(block), "scan and read are passive");
        learn(Perk.IMPRINT, 2);
        player.setYRot(0);
        ObservationAccess.observe(level);
        check(!data.isUnobserved(block), "native player observation");
        use(here, Items.CLOCK);
        message("Face held");
        player.setYRot(180);
        ObservationAccess.observe(level);
        check(block.observed, "observation held");
        learn(Perk.IMPRINT, 3);
        neighbor.setYRot(0);
        use(here, Items.STRING);
        ObservationAccess.observe(level);
        check(block.observed && !QuantumControls.held(level, block), "release does not evict second viewer");
        unlockControl(Perk.PAIR, here, Items.GLASS_PANE);
        use(here, Items.GLASS_PANE);
        message("watched");
        learn(Perk.PAIR, 2);
        use(here, Items.BELL);
        var session = QuantumControls.session(player);
        session.observations.tick(player);
        check(MESSAGES.stream().noneMatch(text -> text.contains("Both ends clear")), "wait for second viewer");
        neighbor.setYRot(180);
        ObservationAccess.observe(level);
        session.observations.tick(player);
        message("Both ends clear");
        learn(Perk.PAIR, 3);
        use(here, Items.REPEATER);
        session.observations.tick(player);
        check(block.observed && level.getBlockState(here).is(Blocks.STONE), "queued view applied natively");
        ObservationAccess.observe(level);
        level.destroyBlock(here, false);
        level.destroyBlock(here.east(2), false);
        var worn = item("coolant_cell");
        worn.setDamageValue(worn.getMaxDamage());
        grid.setItem(0, worn);
        grid.setItem(1, new ItemStack(Items.BLUE_ICE));
        craft(grid, new CoolantCellRefillRecipe(QuantumProgress.id("cell"), CraftingBookCategory.MISC));
        freight(BASE.west(2), worn);
    }

    private static QuantumComputerBlockEntity station(BlockPos pos, ItemStack stack) {
        level.setBlockAndUpdate(pos, com.acikek.qcraft.block.Blocks.QUANTUM_COMPUTER.get().defaultBlockState());
        QuantumComputerData.get(level).add(pos, stack);
        for (var face : QBlock.Face.CARDINALS) {
            var base = item("observer_dependent_block");
            QBlockItem.applyFaces(base, java.util.Collections.nCopies(6, "minecraft:obsidian"));
            face.getOpposite().apply(base, "minecraft:gold_block");
            place(pos.relative(face.direction, 2), base);
        }
        return (QuantumComputerBlockEntity) level.getBlockEntity(pos);
    }

    private static void freight(BlockPos pos, ItemStack cell) {
        var stack = item("quantum_computer");
        EntangledPairRecipe.applyFrequency(stack, UUID.randomUUID());
        var home = station(pos, stack);
        var far = station(pos.east(10), stack);
        var local = pos.east();
        var remote = local.east(10);
        home.setItem(0, cell);
        level.setBlockAndUpdate(local, Blocks.COBBLESTONE.defaultBlockState());
        int wear = cell.getDamageValue();
        unlockControl(Perk.ICE, pos, Items.BLUE_ICE);
        check(cell.getDamageValue() == wear, "untrained cell stays damaged");
        use(pos, Items.BLUE_ICE);
        check(player.getMainHandItem().isEmpty() && cell.getDamageValue() == 0, "one Blue Ice spent");
        learn(Perk.ICE, 2);
        use(pos, Items.GOLD_NUGGET);
        cell.setDamageValue(cell.getMaxDamage() - 1);
        var status = ComputerAccess.status(level, pos);
        check(status == QuantumComputer.Status.READY, "native pylons " + status);
        check(ComputerAccess.energize(level, home, player) == QuantumComputer.Status.SWAP_FAILED, "outbound refuses final charge");
        message("Last charge reserved.");
        cell.setDamageValue(0);
        learn(Perk.ICE, 3);
        use(pos, Items.REDSTONE_TORCH);
        check(ComputerAccess.energize(level, home, player) == QuantumComputer.Status.SWAP_FAILED, "stranded departure refused");
        message("Departure held");
        far.setItem(0, item("coolant_cell"));
        check(ComputerAccess.energize(level, home, player) == QuantumComputer.Status.READY && cell.getDamageValue() == 1
                && level.getBlockState(remote).is(Blocks.COBBLESTONE), "paid native exchange");
        unlockControl(Perk.COOLANT, pos, Items.CHEST);
        check(cell.getDamageValue() == 1 && level.getBlockState(remote).is(Blocks.COBBLESTONE), "no second exchange");
        use(pos, Items.CHEST);
        message("Here: empty | There: 1 blocks");
        learn(Perk.COOLANT, 2);
        use(pos, Items.TRIPWIRE_HOOK);
        message("Sealed.");
        level.setBlockAndUpdate(remote, Blocks.STONE.defaultBlockState());
        check(ComputerAccess.energize(level, home, player) == QuantumComputer.Status.SWAP_FAILED && cell.getDamageValue() == 1, "changed manifest refuses without charge");
        level.setBlockAndUpdate(remote, Blocks.COBBLESTONE.defaultBlockState());
        learn(Perk.COOLANT, 3);
        cell.setDamageValue(cell.getMaxDamage() - 1);
        use(pos, Items.HOPPER);
        var freight = QuantumControls.session(player).freight;
        level.setBlockAndUpdate(local, Blocks.DIRT.defaultBlockState());
        freight.tick(player);
        check(level.getBlockState(local).is(Blocks.DIRT), "return waits for clear bay");
        level.setBlockAndUpdate(local, Blocks.AIR.defaultBlockState());
        freight.tick(player);
        check(level.getBlockState(local).is(Blocks.COBBLESTONE) && level.isEmptyBlock(remote)
                && cell.getDamageValue() == cell.getMaxDamage(), "sealed return spends final charge");
    }
}
