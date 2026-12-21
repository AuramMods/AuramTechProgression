package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.adapt.AdaptEnvironment;
import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.api.player.LearnResult;
import art.arcane.adapt.engine.player.EnginePlayerProfile;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auramprogression.AuramProgression;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.cyclops.integrateddynamics.GeneralConfig;
import org.cyclops.integrateddynamics.RegistryEntries;
import org.cyclops.integrateddynamics.api.evaluate.operator.IOperator;
import org.cyclops.integrateddynamics.api.item.IVariableFacade;
import org.cyclops.integrateddynamics.api.part.PartTarget;
import org.cyclops.integrateddynamics.block.BlockSqueezer;
import org.cyclops.integrateddynamics.blockentity.BlockEntityDryingBasin;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalDryingBasin;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalSqueezer;
import org.cyclops.integrateddynamics.blockentity.BlockEntitySqueezer;
import org.cyclops.integrateddynamics.blockentity.BlockEntityVariablestore;
import org.cyclops.integrateddynamics.core.evaluate.operator.Operators;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeBoolean.ValueBoolean;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeInteger.ValueInteger;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.helper.PartHelpers;
import org.cyclops.integrateddynamics.core.item.OperatorVariableFacade;
import org.cyclops.integrateddynamics.core.item.ValueTypeVariableFacade;
import org.cyclops.integrateddynamics.core.logicprogrammer.OperatorLPElement;
import org.cyclops.integrateddynamics.core.part.PartTypes;
import org.cyclops.integrateddynamics.inventory.container.ContainerLogicProgrammer;
import org.cyclops.integrateddynamics.inventory.container.ContainerPartPanelVariableDriven;
import org.cyclops.integrateddynamics.part.PartTypePanelDisplay;
import org.cyclops.integrateddynamics.part.aspect.Aspects;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class CircuitSurveyFixture {
    private static final Id SKILL = Id.parse("auram:integrator");
    private static final Id SURVEY = Id.parse("auram:integrator/circuit_survey");
    private static final Id FOOT = Id.parse("auram:integrator/press_momentum");
    private static final Id AMBER = Id.parse("auram:integrator/resin_tempering");
    private static final Id LENS = Id.parse("auram:integrator/frugal_drives");
    private static final Id PROMISE = Id.parse("auram:integrator/timed_strokes");
    private static final List<String> messages = new ArrayList<>();
    private static final List<String> labels = new ArrayList<>();
    private static final List<String> visitorLabels = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static ServerPlayer veteran;
    private static BlockPos cable;
    private static BlockEntityVariablestore store;
    private static PartTypePanelDisplay.State panel;
    private static PartTypePanelDisplay.State meter;
    private static BlockPos press;
    private static BlockEntityMechanicalSqueezer drive;
    private static BlockEntityMechanicalDryingBasin basin;
    private static BlockEntityMechanicalDryingBasin other;
    private static BlockEntityDryingBasin manualBasin;
    private static ItemStack checkCard;
    private static int interrupted;
    private static int completedEnergy;
    private static int pressCost;
    private static int basinCost;
    private static int ticks;

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testCircuitSurvey") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testCircuitSurvey") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            if (veteran != null) veteran.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Surveyor");
                    visitor = join(server, "Neighbor");
                    veteran = join(server, "Veteran");
                    cable = new BlockPos(15, player.blockPosition().getY() + 1, 6);
                    player.teleportTo(cable.getX() + 0.5, cable.getY() - 1, cable.getZ() - 2.5);
                }
                case 35 -> setUp();
                case 75 -> {
                    check(ValueInteger.of(16).equals(panel.getDisplayValue()), "working display: " + panel.getDisplayValue());
                    store.getInventory().setItem(1, number(102, 0));
                }
                case 115 -> verify();
                case 155 -> {
                    check(ValueInteger.of(16).equals(panel.getDisplayValue()), "real correction: " + panel.getDisplayValue());
                    LogUtils.getLogger().info("CIRCUIT SURVEY PASS: live correction = 16");
                    startMachines();
                }
                case 175 -> combination();
                case 195 -> plate();
                case 211 -> snapshot();
                case 214 -> {
                    check(messages.stream().anyMatch(line -> line.startsWith("Frozen") && line.contains("#101 = 12")
                            && line.contains("#102 = 0")), "freeze on failure: " + messages + " " + player.getMainHandItem().getTag());
                    store.getInventory().setItem(1, number(102, 3));
                }
                case 217 -> history();
                case 230 -> lens();
                case 239 -> {
                    check(labels.stream().anyMatch(label -> label.contains("No input item")), "idle label " + labels);
                    store.getInventory().setItem(4, number(105, 10));
                    drive.setEnergy(0);
                    loadPress();
                }
                case 246 -> store.getInventory().setItem(4, number(105, 20));
                case 249 -> travel();
                case 260 -> startPromise(1);
                case 272 -> {
                    checkPulse(false);
                    check(20000 - drive.getEnergy() == pressCost && drive.getInventory().getItem(0).isEmpty(), "press energy discount");
                }
                case 284 -> {
                    checkPulse(true);
                    check(20000 - basin.getEnergy() == 2 * basinCost, "powered basin speed bonus");
                    LogUtils.getLogger().info("T08 PASS: native press {} FE and basin {} FE per batch", pressCost, basinCost);
                }
                case 305 -> {
                    checkPulse(false);
                    startPromise(2);
                }
                case 328 -> {
                    checkPulse(false);
                    pour(other);
                }
                case 352 -> checkPulse(true);
                case 375 -> {
                    checkPulse(false);
                    startPromise(3);
                }
                case 397 -> {
                    checkPulse(false);
                    check(basin.getTankInput().isEmpty(), "first member did not finish");
                    completedEnergy = basin.getEnergy();
                    pour(basin);
                    pour(other);
                }
                case 404 -> {
                    interrupted = other.getProgress();
                    check(interrupted > 0, "no partial batch");
                    other.setEnergy(0);
                }
                case 408 -> other.setEnergy(20000);
                case 416 -> resume();
                case 433 -> checkPulse(true);
                case 460 -> {
                    checkPulse(false);
                    check(basin.getTankInput().isEmpty() && other.getTankInput().isEmpty(), "machines failed to release");
                    wrench(new ItemStack(RegistryEntries.ITEM_VARIABLE));
                    check(tap(basin.getBlockPos()).contains("set for 1"), "rebook");
                    wrench(new ItemStack(Items.STICK));
                    check(tap(basin.getBlockPos()).contains("cancelled"), "cancel");
                    var pos = cable.north(3).east();
                    place(pos, RegistryEntries.BLOCK_DRYING_BASIN);
                    manualBasin = (BlockEntityDryingBasin) player.level().getBlockEntity(pos);
                    wrench(new ItemStack(RegistryEntries.ITEM_VARIABLE));
                    check(tap(pos).contains("set for 1"), "manual promise");
                    displayPromise();
                    bucket(pos);
                    check(manualBasin.getCurrentRecipe().orElseThrow().getDuration() == 150, "manual duration");
                }
                case 600 -> {
                    checkPulse(false);
                    check(manualBasin.getProgress() == 140, "unexpected manual speed: " + manualBasin.getProgress());
                }
                case 622 -> {
                    checkPulse(true);
                    check(IntegratorProgress.has(player, "batch/manual_basin"), "manual cast");
                }
                case 642 -> {
                    checkPulse(false);
                    wrench(new ItemStack(RegistryEntries.ITEM_VARIABLE));
                    check(tap(basin.getBlockPos()).contains("set for 1"), "book before disable");
                    displayPromise();
                    enabled(PROMISE, false);
                    pour(basin);
                }
                case 668 -> {
                    checkPulse(false);
                    check(basin.getTankInput().isEmpty(), "disabled job held the machine");
                    enabled(PROMISE, true);
                    wrench(new ItemStack(RegistryEntries.ITEM_VARIABLE));
                    check(tap(basin.getBlockPos()).contains("set for 1"), "disabled booking survived");
                    check(tap(other.getBlockPos()).contains("set for 2"), "second booking");
                    displayPromise();
                    player.level().removeBlock(other.getBlockPos(), false);
                    pour(basin);
                }
                case 697 -> {
                    checkPulse(false);
                    check(basin.getTankInput().isEmpty(), "orphaned promise held the machine");
                    wrench(new ItemStack(RegistryEntries.ITEM_VARIABLE));
                    check(tap(basin.getBlockPos()).contains("set for 1"), "removed job retained its booking");
                    wrench(new ItemStack(Items.STICK));
                    tap(basin.getBlockPos());
                    LogUtils.getLogger().info("T08 PASS: all five perks, 15 purchases, personal receipts and real machine ticks");
                    server.halt(false);
                }
            }
        } catch (Throwable error) {
            LogUtils.getLogger().error("CIRCUIT SURVEY FAIL at tick " + ticks, error);
            server.halt(false);
        }
    }

    private static ServerPlayer join(MinecraftServer server, String name) throws IOException {
        var actor = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.randomUUID(), name));
        if (name.equals("Veteran")) {
            var save = AdaptEnvironment.storageFile("players", actor.getUUID() + ".json").toPath();
            Files.createDirectories(save.getParent());
            Files.writeString(save, "{}", StandardOpenOption.CREATE_NEW);
            var history = new CompoundTag();
            history.putBoolean("batch/manual_press", true);
            var persisted = new CompoundTag();
            persisted.put("auram.integrator", history);
            actor.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        }
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {
                if (actor == player && packet instanceof ClientboundSystemChatPacket chat && !chat.overlay()) {
                    messages.add(chat.content().getString());
                }
                if (packet instanceof ClientboundSetEntityDataPacket data) {
                    for (var entry : data.packedItems()) {
                        if (entry.value() instanceof Optional<?> value && value.orElse(null) instanceof Component text
                                && text.getString().startsWith("#")) (actor == player ? labels : visitorLabels).add(text.getString());
                    }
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
        for (var actor : List.of(player, visitor, veteran)) {
            var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
            AuramSkills.assign(actor, IntegratorProgress.SKILL);
            profile.runtime().getData().giveMasterXp(10000);
            profile.skill(SKILL).addKnowledge(30);
            denied(actor);
        }
        legacy();
        place(cable, RegistryEntries.BLOCK_CABLE);
        place(cable.east(), RegistryEntries.BLOCK_VARIABLE_STORE);
        store = (BlockEntityVariablestore) player.level().getBlockEntity(cable.east());
        var skill = AuramAdapt.profile(player).skill(SKILL);
        double initialXp = skill.xp();
        install(Direction.SOUTH, new ItemStack(PartTypes.REDSTONE_READER.getItem()));
        check(IntegratorProgress.has(player, "part/reader"), "Reader receipt");
        check(skill.xp() > initialXp, "Reader XP");
        denied(player);
        var addition = player.server.getAdvancements().getAdvancement(IntegratorProgress.itemId("logic_operations/arithmetic_addition"));
        check(player.getAdvancements().award(addition, "criteria_0"), "native Display advancement");
        denied(player);
        double readerXp = skill.xp();
        var numerator = number(101, 12);
        var divisor = number(102, 3);
        var ratio = program(Operators.ARITHMETIC_DIVISION, numerator, divisor);
        check(IntegratorProgress.has(player, "card/operator"), "programming receipt: " + ratio.getTag());
        check(skill.xp() > readerXp, "programming XP");
        LogUtils.getLogger().info("CIRCUIT SURVEY work XP: {} -> {} -> {}", initialXp, readerXp, skill.xp());
        var output = program(Operators.ARITHMETIC_ADDITION, ratio, numerator);
        visitor.setItemInHand(InteractionHand.MAIN_HAND, output.copy());
        denied(visitor);
        store.getInventory().setItem(0, numerator);
        store.getInventory().setItem(1, divisor);
        store.getInventory().setItem(2, ratio);
        install(Direction.NORTH, new ItemStack(PartTypes.DISPLAY_PANEL.getItem()));
        var parts = PartHelpers.getPartContainer(player.level(), cable, Direction.NORTH).orElseThrow(IllegalStateException::new);
        panel = (PartTypePanelDisplay.State) parts.getPartState(Direction.NORTH);
        panel.setUpdateInterval(7);
        panel.getInventory().setItem(0, output);
        var reader = parts.getPartState(Direction.SOUTH);
        reader.setUpdateInterval(11);
        place(cable.south(), Blocks.REDSTONE_BLOCK);
        var signal = new ItemStack(RegistryEntries.ITEM_VARIABLE);
        var tag = signal.getOrCreateTag();
        tag.putString("_type", "integrateddynamics:aspect");
        tag.putInt("_id", 103);
        tag.putInt("partId", reader.getId());
        tag.putString("aspectName", Aspects.Read.Redstone.INTEGER_VALUE.getUniqueName().toString());
        install(Direction.WEST, new ItemStack(PartTypes.DISPLAY_PANEL.getItem()));
        meter = (PartTypePanelDisplay.State) parts.getPartState(Direction.WEST);
        meter.getInventory().setItem(0, signal);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RegistryEntries.ITEM_WRENCH));
        player.setShiftKeyDown(true);
        check(inspect(false).isEmpty(), "unlearned survey");
        LogUtils.getLogger().info("CIRCUIT SURVEY: purchased none; parts installed; {} -> {}", ratio.getTag(), output.getTag());
    }

    private static void legacy() {
        var profile = AuramAdapt.profile(veteran);
        var perk = IntegratorAdaptations.Perk.FOOT;
        check(IntegratorProgress.has(veteran, "batch/manual_press") && !IntegratorProgress.has(veteran, "press/landing"), "old receipt only");
        check(profile.hasLegacyUnlock(FOOT) && !profile.hasLegacyUnlock(SURVEY), "personal login capture");
        check(IntegratorAdaptations.benefit(veteran, perk) == 0, "no free legacy activation");
        check(profile.learn(FOOT, 1, LearnOptions.paying()).succeeded() && IntegratorAdaptations.benefit(veteran, perk) == 1,
                "legacy receipt accepts purchase and activation");
        check(profile.preferences().set(FOOT, "enabled", "OFF") && IntegratorAdaptations.benefit(veteran, perk) == 0,
                "legacy receipt respects disabled state");
        LogUtils.getLogger().info("T08 PASS: old manual press receipt imported on login, paid Foot Switch, off state and Survey denial");
    }

    private static void denied(ServerPlayer actor) {
        denied(actor, SURVEY);
    }

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("CIRCUIT SURVEY gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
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

    private static void wrench(ItemStack held) {
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RegistryEntries.ITEM_WRENCH));
        player.setItemInHand(InteractionHand.OFF_HAND, held);
    }

    private static void enabled(Id perk, boolean enabled) {
        check(AuramAdapt.profile(player).preferences().set(perk, "enabled", enabled ? "ON" : "OFF"), "toggle " + perk);
    }

    private static String tap(BlockPos pos) {
        messages.clear();
        var event = new LeftClickBlock(player, pos, Direction.UP, LeftClickBlock.Action.START);
        MinecraftForge.EVENT_BUS.post(event);
        LogUtils.getLogger().info("T08 tap {}: {}", pos, messages);
        check(event.isCanceled(), "unhandled " + pos + " at " + player.position());
        return String.join("\n", messages);
    }

    private static void stand(BlockPos pos) {
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    private static void loadPress() {
        var menu = drive.createMenu(8, player.getInventory(), player);
        menu.setCarried(new ItemStack(RegistryEntries.BLOCK_MENRIL_LOG));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        check(drive.getCurrentRecipe().isPresent(), "press input");
    }

    private static void pour(BlockEntityMechanicalDryingBasin target) {
        bucket(target.getBlockPos());
        check(target.getTankInput().getFluidAmount() == 1000 && target.getCurrentRecipe().isPresent(), "resin bucket");
    }

    private static void bucket(BlockPos pos) {
        var level = player.level();
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RegistryEntries.ITEM_BUCKET_MENRIL_RESIN));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        level.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, hit);
        player.setShiftKeyDown(true);
    }

    private static BlockEntityMechanicalDryingBasin basin(BlockPos pos) {
        place(pos, RegistryEntries.BLOCK_MECHANICAL_DRYING_BASIN);
        var target = (BlockEntityMechanicalDryingBasin) player.level().getBlockEntity(pos);
        target.setEnergy(20000);
        return target;
    }

    private static void startMachines() {
        AuramAdapt.profile(player).skill(SKILL).addKnowledge(50);
        for (var perk : List.of(FOOT, AMBER, LENS, PROMISE)) denied(player, perk);
        press = cable.west(3);
        place(press, RegistryEntries.BLOCK_SQUEEZER);
        var manual = (BlockEntitySqueezer) player.level().getBlockEntity(press);
        land(false);
        denied(player, FOOT);
        manual.getInventory().setItem(0, new ItemStack(RegistryEntries.BLOCK_MENRIL_LOG));
        land(false);
        check(IntegratorProgress.has(player, "press/landing"), "working landing");
        buy(FOOT, 1);
        wrench(ItemStack.EMPTY);
        check(tap(press).contains("Comparator"), "teach");
        land(false);
        check(signal() == 15, "fall");
        land(true);
        check(signal() == 5 && player.level().getBlockState(press).getValue(BlockSqueezer.HEIGHT) == 5, "jump or extra steps");
        enabled(FOOT, false);
        check(signal() == 10, "vanilla height while disabled");
        enabled(FOOT, true);
        stand(cable.north(2));
        place(cable.above(), RegistryEntries.BLOCK_MECHANICAL_SQUEEZER);
        drive = (BlockEntityMechanicalSqueezer) player.level().getBlockEntity(cable.above());
        drive.setEnergy(20000);
        loadPress();
        basin = basin(cable.north(2).east(2));
        other = basin(cable.north(3).west());
        pour(basin);
        for (var perk : List.of(AMBER, LENS, PROMISE)) denied(player, perk);
    }

    private static void land(boolean jump) {
        int height = player.level().getBlockState(press).getValue(BlockSqueezer.HEIGHT);
        player.teleportTo(press.getX() + 0.5, press.getY() + (9 - height) * 0.125, press.getZ() + 0.5);
        if (jump) MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingJumpEvent(player));
        player.setDeltaMovement(0, -0.42, 0);
        RegistryEntries.BLOCK_SQUEEZER.updateEntityAfterFallOn(player.level(), player);
    }

    private static int signal() {
        return player.level().getBlockState(press).getAnalogOutputSignal(player.level(), press);
    }

    private static void combination() {
        for (var perk : List.of(FOOT, AMBER, LENS, PROMISE)) denied(visitor, perk);
        check(signal() == 0, "pulse expiry");
        stand(press.north());
        wrench(ItemStack.EMPTY);
        buy(FOOT, 2);
        check(tap(press).contains("Recording"), "record");
        land(false);
        land(false);
        check(tap(press).contains("Locked"), "lock");
        land(false);
        check(signal() == 0, "partial code");
        land(false);
        check(signal() == 15, "matched code");
    }

    private static void plate() {
        var plate = press.north(2);
        place(plate.below(), Blocks.STONE);
        place(plate.south().below(), Blocks.STONE);
        place(plate, Blocks.STONE_PRESSURE_PLATE);
        place(plate.south(), Blocks.REDSTONE_WIRE);
        stand(plate);
        for (int rank : List.of(2, 3)) {
            if (rank == 3) buy(FOOT, 3);
            MinecraftForge.EVENT_BUS.post(new LivingFallEvent(player, 2, 1));
            check(signal() == 0, "one plate landing");
            MinecraftForge.EVENT_BUS.post(new LivingFallEvent(player, 2, 1));
            check(signal() == (rank == 3 ? 15 : 0), "remote code at " + rank);
        }
        check(AuramAdapt.profile(player).unlearn(FOOT, 0, LearnOptions.paying()).succeeded(), "release Foot Switch");
        stand(cable.north(2));
        LogUtils.getLogger().info("T08 PASS: jump 5 / fall 15, expiry, native steps, combination and wired plate");
    }

    private static void snapshot() {
        for (String proof : List.of("cast/menril", "batch/powered_press", "batch/powered_basin")) {
            check(IntegratorProgress.has(player, proof), "missing receipt: " + proof);
        }
        pressCost = 20000 - drive.getEnergy();
        basinCost = 20000 - basin.getEnergy();
        check(pressCost > 0 && basinCost > 0, "stock energy costs");
        buy(AMBER, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RegistryEntries.BLOCK_CRYSTALIZED_MENRIL_BLOCK));
        player.setItemInHand(InteractionHand.OFF_HAND, panel.getInventory().getItem(0).copy());
        check(tap(cable).contains(" = 16"), "snapshot");
        store.getInventory().setItem(1, number(102, 2));
        check(tap(cable).contains("Saved: 16. Now: 18"), "compare");
        buy(AMBER, 2);
        store.getInventory().setItem(1, number(102, 0));
    }

    private static void history() {
        check(tap(cable).contains("#102 = 0"), "retain frozen inputs");
        buy(AMBER, 3);
        for (int value = 4; value <= 15; value++) {
            store.getInventory().setItem(1, number(102, value));
            tap(cable);
        }
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        for (int value = 14; value >= 5; value--) check(tap(cable).contains("#102 = " + value), "history " + value);
        check(tap(cable).contains("Change 10 of 10"), "history cap");
        enabled(AMBER, false);
        check(inspect(false).isEmpty(), "disabled Amber");
        enabled(AMBER, true);
        var reader = meter.getInventory().getItem(0).copy();
        var threshold = number(105, 20);
        checkCard = program(Operators.RELATIONAL_GT, reader, threshold);
        store.getInventory().setItem(3, reader);
        store.getInventory().setItem(4, threshold);
        store.getInventory().setItem(5, checkCard.copy());
        LogUtils.getLogger().info("T08 PASS: Menril cast, compare, automatic freeze, ten changes and wrap");
    }

    private static void lens() {
        buy(LENS, 1);
        wrench(checkCard);
        var label = tap(drive.getBlockPos());
        check(label.contains("Pinned") && label.endsWith(" = false") && labels.size() == 1, "private pin: " + labels);
        buy(LENS, 2);
    }

    private static void travel() {
        check(visitorLabels.isEmpty() && labels.stream().anyMatch(label -> label.replace(" RF", " FE").contains("Needs " + drive.getEnergyConsumptionRate() + " FE")),
                "energy check or label leak: " + labels);
        check(labels.stream().anyMatch(label -> label.contains(" = true")), "pin did not refresh: " + labels);
        buy(LENS, 3);
        place(cable.north().below(), Blocks.STONE);
        wrench(new ItemStack(Items.COMPASS));
        enabled(LENS, false);
        check(!MinecraftForge.EVENT_BUS.post(new LeftClickBlock(player, drive.getBlockPos(), Direction.UP, LeftClickBlock.Action.START)), "disabled Lens");
        enabled(LENS, true);
        check(tap(drive.getBlockPos()).contains("Reader at") && player.blockPosition().equals(cable.north()), "Reader travel");
        drive.setEnergy(20000);
        wrench(checkCard);
        check(tap(drive.getBlockPos()).contains("Unpinned"), "unpin");
        stand(cable.north(2));
        LogUtils.getLogger().info("T08 PASS: private live pin, ingredient and FE checks, Reader travel: {}", labels);
    }

    private static void startPromise(int rank) {
        buy(PROMISE, rank);
        wrench(new ItemStack(RegistryEntries.ITEM_VARIABLE));
        check(tap(basin.getBlockPos()).contains("set for 1") && IntegratorControls.offhand(player) instanceof PromiseCard, "write card");
        if (rank >= 2) check(tap(other.getBlockPos()).contains("set for 2"), "multiple machines");
        else check(tap(other.getBlockPos()).contains("rank II"), "rank I limit");
        displayPromise();
        pour(basin);
    }

    private static void displayPromise() {
        var target = PartTarget.fromCenter(player.level(), cable, Direction.NORTH);
        var container = PartHelpers.getPartContainer(player.level(), cable, Direction.NORTH).orElseThrow(IllegalStateException::new);
        var menu = new ContainerPartPanelVariableDriven<>(9, player.getInventory(), panel.getInventory(), Optional.of(target),
                Optional.of(container), PartTypes.DISPLAY_PANEL);
        menu.setCarried(player.getOffhandItem());
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.removed(player);
        check(panel.getInventory().getItem(0).getTag().hasUUID("job"), "card not installed");
    }

    private static void checkPulse(boolean high) {
        LogUtils.getLogger().info("T08 display at {}: {} (expected {})", ticks, panel.getDisplayValue(), high);
        check(ValueBoolean.of(high).equals(panel.getDisplayValue()), "promise: " + panel.getGlobalErrors());
    }

    private static void resume() {
        checkPulse(false);
        check(other.getProgress() == interrupted && other.getEnergy() == 20000 && basin.getEnergy() == completedEnergy,
                "paused job spent energy or lost progress");
        wrench(new ItemStack(Items.REDSTONE_TORCH));
        check(tap(other.getBlockPos()).contains("Restarted"), "restart job");
        LogUtils.getLogger().info("T08 PASS: power cut held progress at {}, no duplicate work", interrupted);
    }

    private static void verify() {
        check(panel.getDisplayValue() == null && !panel.getGlobalErrors().isEmpty(), "no live error");
        var profile = AuramAdapt.profile(player);
        int power = profile.power();
        long knowledge = profile.skill(SKILL).knowledge();
        double xp = profile.skill(SKILL).xp();
        var live = panel.getInventory().getItem(0).copy();
        var errors = List.copyOf(panel.getGlobalErrors());
        String badId = "#" + store.getInventory().getItem(2).getTag().getInt("_id");
        for (int rank = 1; rank <= 3; rank++) {
            var result = profile.learn(SURVEY, rank, LearnOptions.paying());
            LogUtils.getLogger().info("CIRCUIT SURVEY purchase {}: {} level {} knowledge {} power {}/{}", rank, result.status(),
                    result.toLevel(), profile.skill(SKILL).knowledge(), profile.power(), profile.maxPower());
            check(result.succeeded() && result.toLevel() == rank, "learn " + rank);
            knowledge -= rank == 3 ? 4 : 3;
            check(profile.skill(SKILL).knowledge() == knowledge && profile.power() == power + 1, "price");
            player.setItemInHand(InteractionHand.OFF_HAND, number(104, 3));
            String report = inspect(true);
            check(report.contains("7 ticks") && report.contains("11 ticks") && report.replace(" RF", " FE").contains(" FE"), "settings");
            check(report.contains("→ " + badId) == (rank >= 2), "trace");
            check(report.contains("Replay with #102 = 3:") == (rank == 3), "trial");
            if (rank == 3) check(report.contains(" = 16"), "corrected output");
        }
        check(ValueInteger.of(15).equals(meter.getDisplayValue()), "live redstone reading: " + meter.getDisplayValue());
        check(inspect(Direction.WEST, true).contains("#103 = 15"), "cached reading");
        player.setItemInHand(InteractionHand.OFF_HAND, live.copy());
        check(inspect(Direction.WEST, true).contains("→ " + badId), "offhand trace");
        player.setItemInHand(InteractionHand.OFF_HAND, number(104, 3));
        verifyEnergy();
        verifyPermissions();
        verifyReplay();
        check(ItemStack.matches(live, panel.getInventory().getItem(0)) && panel.getDisplayValue() == null
                && ValueInteger.of(15).equals(meter.getDisplayValue())
                && errors.equals(panel.getGlobalErrors()) && ItemStack.matches(store.getInventory().getItem(1), number(102, 0)), "live mutation");
        check(profile.skill(SKILL).xp() == xp, "preview XP");
        player.setShiftKeyDown(false);
        check(inspect(false).isEmpty(), "ordinary Wrench");
        player.setShiftKeyDown(true);
        check(profile.preferences().set(SURVEY, "enabled", "OFF") && inspect(false).isEmpty(), "disabled");
        check(profile.preferences().set(SURVEY, "enabled", "ON") && inspect(true).contains(" = 16"), "enabled");
        AuramSkills.unassign(player, IntegratorProgress.SKILL);
        check(inspect(false).isEmpty(), "unassigned");
        AuramSkills.assign(player, IntegratorProgress.SKILL);
        check(profile.unlearn(SURVEY, 0, LearnOptions.paying()).succeeded() && inspect(false).isEmpty(), "unlearned");
        store.getInventory().setItem(1, number(102, 3));
    }

    private static void verifyEnergy() {
        int multiplier = GeneralConfig.energyConsumptionMultiplier;
        try {
            GeneralConfig.energyConsumptionMultiplier = 2;
            var grid = NetworkHelpers.getNetwork(player.level(), cable, Direction.NORTH).orElseThrow(IllegalStateException::new);
            var energy = NetworkHelpers.getEnergyNetwork(grid).orElseThrow(IllegalStateException::new);
            int rate = energy.getConsumptionRate();
            check(rate > 0 && inspect(true).replace(" RF", " FE").contains("Grid upkeep: " + rate + " FE"), "grid upkeep: " + rate);
        } finally {
            GeneralConfig.energyConsumptionMultiplier = multiplier;
        }
    }

    private static void verifyPermissions() {
        messages.clear();
        var denied = new LeftClickBlock(player, cable, Direction.NORTH, LeftClickBlock.Action.START);
        denied.setUseBlock(Event.Result.DENY);
        MinecraftForge.EVENT_BUS.post(denied);
        check(messages.isEmpty(), "denied event");
        var data = FTBChunksAPI.api().getManager().getOrCreateData(visitor);
        var source = visitor.createCommandSourceStack();
        var remote = new ChunkDimPos(player.level(), cable.east());
        check(data.claim(source, remote, false).isSuccess(), "claim store");
        String report = inspect(true);
        check(!report.contains(" = 16") && !report.contains(" = 12") && report.contains("upkeep unavailable"), "claimed store");
        check(data.unclaim(source, remote, false).isSuccess(), "release store");
        var local = new ChunkDimPos(player.level(), cable);
        check(data.claim(source, local, false).isSuccess(), "claim cable");
        check(inspect(true).isEmpty(), "claimed cable");
        check(data.unclaim(source, local, false).isSuccess(), "release cable");
        check(inspect(true).contains(" = 16"), "permission restored");
    }

    private static void verifyReplay() {
        var inputs = new HashMap<Integer, IVariableFacade>();
        inputs.put(1, new ValueTypeVariableFacade<>(1, ValueTypes.BOOLEAN, ValueBoolean.of(true)));
        inputs.put(2, new ValueTypeVariableFacade<>(2, ValueTypes.INTEGER, ValueInteger.of(12)));
        inputs.put(3, new ValueTypeVariableFacade<>(3, ValueTypes.INTEGER, ValueInteger.of(0)));
        var division = new OperatorVariableFacade(4, Operators.ARITHMETIC_DIVISION, new int[]{2, 3});
        inputs.put(4, division);
        var choice = new OperatorVariableFacade(5, Operators.GENERAL_CHOICE, new int[]{1, 2, 4});
        var frozen = CircuitReplay.capture(choice, inputs::get, reader -> null);
        inputs.clear();
        messages.clear();
        frozen.report(line -> messages.add(line.getString()), 3, ValueBoolean.of(false));
        check(messages.get(0).endsWith(" = 12") && messages.stream().anyMatch(line -> line.startsWith("Replay with #1")
                && line.contains("Division by zero")), "frozen choice: " + messages);
        check(choice.getExpression() == null && division.getExpression() == null, "created live expression");
        check(trace(choice).contains("#1: Check the card"), "missing reference");
        check(trace(new OperatorVariableFacade(6, Operators.GENERAL_IDENTITY, new int[]{6})).contains("loops back"), "cycle");
        check(trace(new OperatorVariableFacade(7, Operators.STRING_ERROR, new int[]{2})).contains("cannot run"), "unsafe operator");
        LogUtils.getLogger().info("CIRCUIT SURVEY PASS: detached choice, missing input, cycle, blocked operator");
    }

    private static String trace(OperatorVariableFacade card) {
        messages.clear();
        CircuitReplay.capture(card, id -> null, reader -> null).report(line -> messages.add(line.getString()), 2, null);
        return messages.get(0);
    }

    private static String inspect(boolean handled) {
        return inspect(Direction.NORTH, handled);
    }

    private static String inspect(Direction face, boolean handled) {
        messages.clear();
        var event = new LeftClickBlock(player, cable, face, LeftClickBlock.Action.START);
        MinecraftForge.EVENT_BUS.post(event);
        LogUtils.getLogger().info("CIRCUIT SURVEY report: {}", messages);
        check(event.isCanceled() == handled, "handled " + handled);
        return String.join("\n", messages);
    }

    private static void place(BlockPos pos, Block block) {
        var level = player.level();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        block.setPlacedBy(level, pos, level.getBlockState(pos), player, new ItemStack(block));
    }

    private static void install(Direction side, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(cable), side, cable, false);
        stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        check(stack.isEmpty(), "place " + side);
    }

    private static ItemStack number(int id, int value) {
        var stack = new ItemStack(RegistryEntries.ITEM_VARIABLE);
        var tag = stack.getOrCreateTag();
        tag.putString("_type", "integrateddynamics:valuetype");
        tag.putInt("_id", id);
        tag.putString("typeName", "integrateddynamics:integer");
        tag.putInt("value", value);
        return stack;
    }

    private static ItemStack program(IOperator operator, ItemStack left, ItemStack right) {
        var menu = new ContainerLogicProgrammer(1, player.getInventory());
        menu.setActiveElement(new OperatorLPElement(operator), 0, 0);
        menu.getTemporaryInputSlots().setItem(0, left.copy());
        menu.getTemporaryInputSlots().setItem(1, right.copy());
        menu.getSlot(0).set(new ItemStack(RegistryEntries.ITEM_VARIABLE));
        menu.onDirty();
        return menu.getSlot(0).getItem().copy();
    }

    private static void check(boolean valid, String reason) {
        if (!valid) throw new AssertionError(reason);
    }
}
