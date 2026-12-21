package art.arcane.auramtechprogression.compat.projectred;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.playtest.TechPlaytest;
import codechicken.multipart.block.TileMultipart;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import mrtjp.projectred.expansion.inventory.container.ChargingBenchMenu;
import mrtjp.projectred.expansion.tile.ChargingBenchBlockEntity;
import mrtjp.projectred.fabrication.engine.ICSimulationContainer;
import mrtjp.projectred.fabrication.engine.PRFabricationEngine;
import mrtjp.projectred.fabrication.engine.gates.BufferGateTile;
import mrtjp.projectred.fabrication.engine.gates.NOTGateTile;
import mrtjp.projectred.fabrication.inventory.container.LithographyTableMenu;
import mrtjp.projectred.fabrication.inventory.container.PackagingTableMenu;
import mrtjp.projectred.fabrication.inventory.container.PlottingTableMenu;
import mrtjp.projectred.fabrication.part.FabricatedGatePart;
import mrtjp.projectred.fabrication.tile.FabricationMachineBlockEntity;
import mrtjp.projectred.fabrication.tile.LithographyTableBlockEntity;
import mrtjp.projectred.fabrication.tile.PackagingTableBlockEntity;
import mrtjp.projectred.fabrication.tile.PlottingTableBlockEntity;
import mrtjp.projectred.integration.GateType;
import mrtjp.projectred.integration.part.SimpleGatePart;
import mrtjp.projectred.transmission.WireType;
import mrtjp.projectred.transmission.part.BundledCablePart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.projectred.ElectricianAdaptations.Perk;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class ElectricianFixture {
    private static final BlockPos BASE = TechPlaytest.site("Electrician");
    private static final Id SKILL = Id.parse("auram:electrician");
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
        if (!TechPlaytest.active("Electrician", event)) return;
        var server = event.getServer();
        if (server.getTickCount() < 10) return;
        try {
            if (player == null) {
                level = server.overworld();
                for (BlockPos pos : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, -1, 4))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                player = join("Electrician");
                neighbor = join("Observer");
                return;
            }
            var profile = AuramAdapt.profile(player);
            var position = Vec3.atBottomCenterOf(BASE.north(2));
            if (!TechPlaytest.ready(player, position) | !TechPlaytest.ready(neighbor, position)) return;
            ElectricianProgress.discover(player);
            profile.skill(SKILL).addKnowledge(100);
            for (var perk : Perk.values()) {
                check(TechPlaytest.locked(player, SKILL, perk.id).status() == LearnResult.Status.CANCELLED,
                        perk + " locked without proof");
            }
            bypass();
            wiring();
            workshop();
            TechPlaytest.finish("Electrician", null);
            LogUtils.getLogger().info("ELECTRICIAN PASS");
        } catch (Throwable failure) {
            LogUtils.getLogger().error("ELECTRICIAN FAIL", failure);
            TechPlaytest.finish("Electrician", failure);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        LogUtils.getLogger().info("ELECTRICIAN OK {}", message);
    }

    private static void message(String expected) {
        check(MESSAGES.stream().anyMatch(text -> text.contains(expected)), "feedback: " + expected);
    }

    private static void learn(Perk perk, int rank) {
        var profile = AuramAdapt.profile(player);
        if (rank == 1) check(ElectricianProgress.has(player, perk.proof) && !ElectricianProgress.has(neighbor, perk.proof), perk + " personal");
        long before = profile.skill(SKILL).knowledge();
        int power = profile.power();
        var result = profile.learn(perk.id, rank, LearnOptions.paying().quietly());
        check(result.succeeded() && ElectricianAdaptations.rank(player, perk) == rank
                && before - profile.skill(SKILL).knowledge() == (rank == 3 ? 4 : 3)
                && Math.abs(profile.power() - power) == (rank == 1 ? 1 : 0), perk + " " + rank + " paid " + result.status());
    }

    private static void unlock(Perk perk, java.util.function.BooleanSupplier stock) {
        TechPlaytest.unlock(player, perk.id, () -> learn(perk, 1), () -> ElectricianAdaptations.rank(player, perk), stock);
    }

    private static ItemStack item(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("projectred_" + id)));
        if (stack.isEmpty()) throw new AssertionError(id);
        return stack;
    }

    private static void hold(ItemStack main, ItemStack off) {
        player.setItemInHand(InteractionHand.MAIN_HAND, main);
        player.setItemInHand(InteractionHand.OFF_HAND, off);
    }

    private static void advance(int ticks) {
        ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(level.getGameTime() + ticks);
    }

    private static void bypass() {
        var gate = (SimpleGatePart) GateType.OR.newPart();
        gate.setSide(0);
        TileMultipart.addPart(level, BASE, gate);
        var tool = item("core:screwdriver");
        hold(tool, ItemStack.EMPTY);
        gate.activate(player, null, tool, InteractionHand.MAIN_HAND);
        level.setBlockAndUpdate(BASE.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(BASE.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        hold(tool, new ItemStack(Items.REDSTONE));
        int wear = tool.getDamageValue();
        player.moveTo(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5, 0, 90);
        unlock(Perk.SERVICE, () -> !TechPlaytest.sneakUse(player, BASE, Direction.UP)
                && LiveBypass.output(gate, 0) == 0 && tool.getDamageValue() == wear);
        check(TechPlaytest.sneakUse(player, BASE, Direction.UP) && LiveBypass.output(gate, 0) == 15 && tool.getDamageValue() > wear, "inputs bridged and screwdriver paid");
        player.setPos(Vec3.atBottomCenterOf(BASE.north(2)));
        learn(Perk.SERVICE, 2);
        var mount = gate.tile();
        hold(tool, GateType.BUFFER.makeStack());
        LiveBypass.use(player, gate, 2);
        var buffer = (SimpleGatePart) ((TileMultipart) level.getBlockEntity(BASE)).getSlottedPart(0);
        level.removeBlock(BASE.east(), false);
        level.removeBlock(BASE.south(), false);
        LiveBypass.tick(level.getServer());
        check(mount == buffer.tile() && buffer.getGateType() == GateType.BUFFER && player.getOffhandItem().isEmpty()
                && player.getInventory().contains(GateType.OR.makeStack()) && powered(buffer), "lift returns gate, holds native output");
        learn(Perk.SERVICE, 3);
        hold(tool, GateType.AND.makeStack());
        LiveBypass.use(player, buffer, 3);
        LiveBypass.tick(level.getServer());
        check(!player.getOffhandItem().isEmpty(), "replacement waits");
        advance(1);
        LiveBypass.tick(level.getServer());
        var replacement = (SimpleGatePart) ((TileMultipart) level.getBlockEntity(BASE)).getSlottedPart(0);
        check(replacement.getGateType() == GateType.AND && player.getOffhandItem().isEmpty() && !powered(replacement), "quiet tick installs replacement");
        replacement.tile().remPart(replacement);
    }

    private static boolean powered(mrtjp.projectred.integration.part.RedstoneGatePart gate) {
        for (int side = 0; side < 6; side++) if (gate.strongPowerLevel(side) > 0) return true;
        return false;
    }

    private static void insert(AbstractContainerMenu menu, int slot, ItemStack stack) {
        player.containerMenu = menu;
        menu.setCarried(stack);
        menu.clicked(36 + slot, 0, ClickType.PICKUP, player);
        check(menu.getCarried().isEmpty() && menu.getSlot(36 + slot).hasItem(), "menu deposit " + slot);
        player.containerMenu = player.inventoryMenu;
    }

    private static void machine(String id) {
        level.setBlockAndUpdate(BASE, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("projectred_" + id)).defaultBlockState());
    }

    private static void wiring() {
        machine("expansion:charging_bench");
        var charger = (ChargingBenchBlockEntity) level.getBlockEntity(BASE);
        var nbt = new CompoundTag();
        charger.saveToNBT(nbt);
        nbt.putInt("storage", 100);
        charger.loadFromNBT(nbt);
        var battery = item("expansion:battery");
        battery.setDamageValue(100);
        insert(new ChargingBenchMenu(player.getInventory(), charger, 3), 0, battery);
        charger.tick();
        check(charger.getPowerStored() == 85 && charger.getInventory().getItem(0).getDamageValue() == 85, "native charge 15");
        battery = charger.getInventory().removeItemNoUpdate(0);
        var lever = BASE.east(2);
        level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        hold(battery, ItemStack.EMPTY);
        var untouched = battery.copy();
        unlock(Perk.CHARGE, () -> !TechPlaytest.sneakUse(player, lever, Direction.UP)
                && ItemStack.matches(untouched, player.getMainHandItem()) && !level.getBlockState(lever).getValue(LeverBlock.POWERED));
        check(TechPlaytest.sneakUse(player, lever, Direction.UP), "linked lever");
        battery.setDamageValue(battery.getMaxDamage() - 9);
        PocketRemote.use(player, 1);
        check(!level.getBlockState(lever).getValue(LeverBlock.POWERED) && battery.getDamageValue() == battery.getMaxDamage() - 9,
                "insufficient charge leaves lever and battery unchanged");
        battery.setDamageValue(85);
        PocketRemote.use(player, 1);
        check(level.getBlockState(lever).getValue(LeverBlock.POWERED) && player.getMainHandItem().getDamageValue() == 95, "lever costs 10");
        level.removeBlock(BASE, false);
        var cable = new BundledCablePart(WireType.BUNDLED_NEUTRAL);
        var tail = new BundledCablePart(WireType.BUNDLED_NEUTRAL);
        TileMultipart.addPart(level, BASE, cable);
        var id = cable.getType().getRegistryName();
        ElectricianMeter.measure(player, BASE, Direction.UP, cable.tile(), cable, id, 0);
        check(!ElectricianProgress.has(player, Perk.SURVEY.proof), "open wire gives no proof");
        TileMultipart.addPart(level, BASE.west(), tail);
        unlock(Perk.SURVEY, () -> ElectricianMeter.measure(player, BASE, Direction.UP, cable.tile(), cable, id,
                ElectricianAdaptations.at(player, Perk.SURVEY, BASE)).stream().noneMatch(line -> line.getString().contains("black 0")));
        var reading = ElectricianMeter.measure(player, BASE, Direction.UP, cable.tile(), cable, id, 1);
        check(reading.stream().anyMatch(line -> line.getString().contains("black 0"))
                && reading.stream().anyMatch(line -> line.getString().contains("west")), "all channels and connected side");
        learn(Perk.CHARGE, 2);
        learn(Perk.SURVEY, 2);
        hold(player.getMainHandItem(), new ItemStack(Items.RED_DYE));
        PocketRemote.link(player, cable, BASE, 2);
        PocketRemote.use(player, 2);
        check((cable.getSignal()[14] & 255) == 255 && (tail.getSignal()[14] & 255) == 254 && tail.getSignal()[15] == 0, "red pulse propagates only on red");
        GridTrace.probe(player, tail, DyeColor.RED, false);
        message("peak 255 at " + BASE.toShortString());
        advance(4);
        PocketRemote.tick(level.getServer());
        check(tail.getSignal()[14] == 0, "pulse expires");
        learn(Perk.SURVEY, 3);
        learn(Perk.CHARGE, 3);
        GridTrace.probe(player, tail, DyeColor.RED, true);
        cable.getSignal()[14] = 1;
        GridTrace.tick(level.getServer());
        advance(2);
        tail.getSignal()[14] = 1;
        GridTrace.tick(level.getServer());
        message("last at " + BASE.west().toShortString() + " (+2 ticks)");
        cable.setSignal(null);
        tail.setSignal(null);
        hold(player.getMainHandItem(), new ItemStack(Items.BOOK));
        PocketRemote.use(player, 3);
        hold(player.getMainHandItem(), ItemStack.EMPTY);
        PocketRemote.use(player, 3);
        GridTrace.tick(level.getServer());
        advance(5);
        PocketRemote.tick(level.getServer());
        PocketRemote.link(player, null, lever, 3);
        PocketRemote.use(player, 3);
        hold(player.getMainHandItem(), new ItemStack(Items.PAPER));
        PocketRemote.use(player, 3);
        PocketRemote.tick(level.getServer());
        check((tail.getSignal()[14] & 255) == 254, "recorded cable replayed");
        advance(5);
        PocketRemote.tick(level.getServer());
        check(level.getBlockState(lever).getValue(LeverBlock.POWERED) && player.getMainHandItem().getDamageValue() == 145, "recorded lever replayed at real cost");
        cable.tile().remPart(cable);
        tail.tile().remPart(tail);
    }

    private static CompoundTag design(boolean inverse) {
        var engine = PRFabricationEngine.instance;
        var assembler = engine.newAssembler();
        assembler.addGate(assembler.allocGateID(), inverse ? new NOTGateTile.NOTGate() : new BufferGateTile.BufferGate(),
                List.of(PRFabricationEngine.inputRegisterId(2, 0)), List.of(PRFabricationEngine.outputRegisterId(0, 0)));
        var data = new CompoundTag();
        data.putString("flat_map", engine.serializeFlatMap(assembler.result()));
        data.putBoolean("is_built", true);
        data.putInt("compile_format", 1);
        data.putString("ic_name", inverse ? "NOT" : "Buffer");
        var ports = new CompoundTag();
        ports.putByte("if0", (byte) 1);
        ports.putByte("if2", (byte) 1);
        ports.putByte("rmask", (byte) 20);
        data.put("io_spec", ports);
        var map = new CompoundTag();
        var tiles = new ListTag();
        for (int index = 0; index < 3; index++) {
            var tile = new CompoundTag();
            tile.putByte("_id", (byte) (index == 1 ? inverse ? 18 : 23 : 80));
            tile.putByte("_z", (byte) (index - 1));
            tiles.add(tile);
        }
        map.put("tiles", tiles);
        data.put("tile_map", map);
        data.putInt("tile_count", 3);
        return data;
    }

    private static void complete(FabricationMachineBlockEntity tile, int duration) {
        var power = new CompoundTag();
        power.putDouble("vCap", 100);
        tile.getConductor(0).load(power);
        tile.tick();
        check(tile.getRemainingWork() == duration, "native fabrication time " + tile.getRemainingWork() + " of " + duration);
        for (int tick = 0; tick < duration; tick++) tile.tick();
    }

    private static FabricatedGatePart install(CompoundTag design) {
        var circuit = new ICSimulationContainer();
        circuit.setFlatMap(PRFabricationEngine.instance.deserializeFlatMap(design.getString("flat_map")));
        circuit.simulate();
        circuit.pullOutputs();
        var state = new CompoundTag();
        circuit.save(state);
        state.put("item_stack", design.copy());
        state.put("io_spec", design.getCompound("io_spec").copy());
        state.putInt("compile_format", 1);
        state.putLong("schedTime", -1);
        var part = new FabricatedGatePart();
        part.load(state);
        part.setSide(0);
        TileMultipart.addPart(level, BASE, part);
        return part;
    }

    private static void workshop() {
        machine("fabrication:plotting_table");
        var plot = (PlottingTableBlockEntity) level.getBlockEntity(BASE);
        var blueprint = item("fabrication:ic_blueprint");
        blueprint.setTag(design(false));
        plot.getInventory().setItem(0, blueprint);
        insert(new PlottingTableMenu(player.getInventory(), plot, 4), 1, item("fabrication:blank_photomask"));
        complete(plot, 200);
        var mask = plot.getInventory().removeItemNoUpdate(2);
        check(mask.getOrCreateTag().getByteArray("auram.mask.v1").length == 21, "native mask carries three tiles");
        machine("fabrication:lithography_table");
        var etch = (LithographyTableBlockEntity) level.getBlockEntity(BASE);
        etch.getInventory().setItem(0, mask);
        for (int attempt = 0; attempt < 5 && etch.getInventory().getItem(2).isEmpty(); attempt++) {
            insert(new LithographyTableMenu(player.getInventory(), etch, 5), 1, item("fabrication:rough_silicon_wafer"));
            complete(etch, 1200);
            etch.getInventory().removeItemNoUpdate(3);
        }
        var die = etch.getInventory().removeItemNoUpdate(2);
        mask = etch.getInventory().removeItemNoUpdate(0);
        check(!die.isEmpty(), "valid die produced");
        machine("fabrication:packaging_table");
        var pack = (PackagingTableBlockEntity) level.getBlockEntity(BASE);
        for (int slot = 0; slot < 9; slot++) if (slot != 4) {
            pack.getInventory().setItem(slot, item(slot == 1 || slot == 7 ? "core:conductive_plate" : "core:plate"));
        }
        insert(new PackagingTableMenu(player.getInventory(), pack, 6), 4, die.copyWithCount(1));
        complete(pack, 400);
        var packaged = pack.getInventory().removeItemNoUpdate(9);
        check(packaged.getOrCreateTag().equals(mask.getTag()) && pack.getInventory().isEmpty(), "paid package retains compiled mask");
        level.removeBlock(BASE, false);
        var gate = install(packaged.getTag());
        hold(mask, ItemStack.EMPTY);
        player.moveTo(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5, 0, 90);
        unlock(Perk.PLOT, () -> !TechPlaytest.sneakUse(player, BASE, Direction.UP)
                && MESSAGES.stream().noneMatch(text -> text.contains("matching tiles")));
        check(TechPlaytest.sneakUse(player, BASE, Direction.UP), "read mask");
        message("Green: 3 matching tiles");
        learn(Perk.PLOT, 2);
        byte[] tiles = mask.getTag().getByteArray("auram.mask.v1");
        tiles[6]++;
        tiles[10] = 18;
        Fabrication.use(player, gate, Perk.PLOT, 2);
        message("Crossed red alloy wire");
        message("Changed not gate");
        learn(Perk.PLOT, 3);
        hold(mask, new ItemStack(Items.PAPER));
        Fabrication.use(player, gate, Perk.PLOT, 3);
        message("1 × red alloy wire");
        check(gate.getItem().getTag().equals(packaged.getTag()), "mask preview does not modify gate");
        hold(die, ItemStack.EMPTY);
        unlock(Perk.ETCH, () -> !TechPlaytest.sneakUse(player, BASE, Direction.UP)
                && !player.getPersistentData().contains("auram.electrician.clip"));
        check(TechPlaytest.sneakUse(player, BASE, Direction.UP), "record die");
        var live = ((Fabrication.Live) gate).auram$circuit();
        for (int tick = 0; tick < 20; tick++) {
            live.setInput(2, (short) (tick == 2 || tick == 8 ? 1 : 0));
            Fabrication.tick(level.getServer());
        }
        var clip = player.getPersistentData().getCompound("auram.electrician.clip");
        long[] expected = new long[20];
        expected[2] = expected[8] = 1;
        check(Arrays.equals(clip.getLongArray("outputs"), expected), "native engine replays two recorded pulses");
        Fabrication.replay(player, 1);
        message("Tick 3 in 0000 0000 0001 0000 out 0001");
        learn(Perk.ETCH, 2);
        hold(die, new ItemStack(Items.CLOCK));
        for (int tick = 0; tick < 3; tick++) Fabrication.replay(player, 2);
        check(clip.getInt("cursor") == 3, "manual replay steps once per click");
        learn(Perk.ETCH, 3);
        hold(die, new ItemStack(Items.PAPER));
        Fabrication.replay(player, 3);
        check(player.getPersistentData().getCompound("PlayerPersisted").contains("auram.electrician.test"), "passing regression saved");
        gate.tile().remPart(gate);
        gate = install(mrtjp.projectred.fabrication.editor.EditorDataUtils.createFabricationCopy(design(true)));
        hold(packaged, ItemStack.EMPTY);
        var original = gate;
        unlock(Perk.PACKAGE, () -> !TechPlaytest.sneakUse(player, BASE, Direction.UP) && powered(original));
        check(TechPlaytest.sneakUse(player, BASE, Direction.UP), "compare spare");
        check(powered(gate), "comparison leaves original inverter connected");
        learn(Perk.PACKAGE, 2);
        hold(packaged, new ItemStack(Items.LEVER));
        Fabrication.use(player, gate, Perk.PACKAGE, 2);
        check(!powered(gate), "spare now drives native output");
        Fabrication.use(player, gate, Perk.PACKAGE, 2);
        check(powered(gate), "manual return to original");
        learn(Perk.PACKAGE, 3);
        hold(packaged, new ItemStack(Items.COMPARATOR));
        Fabrication.use(player, gate, Perk.PACKAGE, 3);
        check(!powered(gate), "saved regression fails inverter and selects buffer");
        hold(ItemStack.EMPTY, ItemStack.EMPTY);
        Fabrication.tick(level.getServer());
        check(powered(gate), "spare removal restores original");
    }
}
