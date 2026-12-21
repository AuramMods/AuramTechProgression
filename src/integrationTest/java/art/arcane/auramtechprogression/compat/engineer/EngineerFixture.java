package art.arcane.auramtechprogression.compat.engineer;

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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralMix;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.common.blocks.metal.ChargingStationBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.ClocheBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.SampleDrillBlockEntity;
import blusunrize.immersiveengineering.common.blocks.multiblocks.IEMultiblocks;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.CokeOvenLogic;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.DieselGeneratorLogic;
import blusunrize.immersiveengineering.common.items.RailgunItem;
import blusunrize.immersiveengineering.common.items.WireCoilItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class EngineerFixture {
    private static final Id SKILL = Id.parse("auram:engineer");
    private static final List<String> messages = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static BlockPos base;
    private static int ticks;

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testEngineer") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testEngineer") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Engineer");
                    visitor = join(server, "Neighbor");
                    base = new BlockPos(3, 165, 6);
                    player.teleportTo(3, 165, 6);
                    player.setNoGravity(true);
                }
                case 35 -> {
                    for (var actor : List.of(player, visitor)) {
                        var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
                        AuramSkills.assign(actor, EngineerProgress.SKILL);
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
            LogUtils.getLogger().error("T06 FAIL at tick " + ticks, error);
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

    private static final Id WIRE = Id.parse("auram:engineer/line_surveyor");
    private static final Id COKE = Id.parse("auram:engineer/coking_practice");
    private static final Id SEED = Id.parse("auram:engineer/glasshouse_timing");
    private static final Id CORE = Id.parse("auram:engineer/survey_drill_economy");
    private static final Id STRIKE = Id.parse("auram:engineer/charge_controller");
    private static final Id TOW = Id.parse("auram:engineer/diesel_metering");
    private static MinecartChest lead;
    private static MinecartChest rear;

    private static ItemStack stack(String path) {
        var item = new ItemStack(BuiltInRegistries.ITEM.get(EngineerProgress.id(path)));
        check(!item.isEmpty(), path);
        return item;
    }

    private static void place(BlockPos pos, Block block) {
        player.level().setBlockAndUpdate(pos, block.defaultBlockState());
        EngineerProgress.establishOwner(player.level().getBlockEntity(pos), player);
    }

    private static void setUp() {
        for (var perk : List.of(WIRE, COKE, SEED, CORE, STRIKE, TOW)) denied(player, perk);
        for (int offset : List.of(0, 4, 8, 12)) {
            place(base.east(offset).above(), Blocks.STONE);
            place(base.east(offset).below(), Blocks.STONE);
            place(base.east(offset), BuiltInRegistries.BLOCK.get(EngineerProgress.id("connector_lv_relay")));
        }
    }

    private static void run(MinecraftServer server) {
        switch (ticks) {
            case 39 -> {
                var coil = stack("wirecoil_copper");
                coil.setCount(3);
                hands(coil, ItemStack.EMPTY);
                player.setShiftKeyDown(false);
                for (var pos : List.of(base, base.east(4))) WireCoilItem.doCoilUse((WireCoilItem) coil.getItem(), player,
                        player.level(), pos, InteractionHand.MAIN_HAND, Direction.UP, pos.getX() + .5f, pos.getY() + .5f, pos.getZ() + .5f);
                check(coil.getCount() == 2, "wire proof");
                buy(WIRE, 1);
                hands(coil, ItemStack.EMPTY);
                tap(base.east(4));
                place(base.east(6), Blocks.STONE);
                check(tap(base.east(8)).contains("Blocked"), "obstacle");
                place(base.east(6), Blocks.AIR);
                check(tap(base.east(8)).contains("Sag") && coil.getCount() == 2, "sag");
                buy(WIRE, 2);
                tap(base.east(4));
                tap(base.east(8));
                tap(base.east(12));
                check(tap(base.east(12)).contains("Connected 2") && coil.isEmpty(), "pull");
                buy(WIRE, 3);
                hands(stack("crate"), ItemStack.EMPTY);
                tap(base.east(12));
                check(player.getMainHandItem().isEmpty(), "trolley");
                signals();
                crops();
            }
            case 80 -> {
                check(player.level().getEntitiesOfClass(ItemEntity.class, new AABB(base.east(8)).inflate(1.5)).stream()
                        .anyMatch(item -> FieldKit.is(item.getItem(), "crate")), "crate arrival");
                for (var perk : List.of(WIRE, COKE, SEED)) check(AuramAdapt.profile(player).unlearn(perk, 0, LearnOptions.paying()).succeeded(), "release");
                survey();
                generator();
                shots();
                for (var perk : List.of(WIRE, COKE, SEED, CORE, STRIKE, TOW)) denied(visitor, perk);
                var track = base.south(9);
                for (int index = 0; index <= 10; index++) {
                    var pos = track.east(index).above(index >= 5 ? 1 : 0);
                    place(pos.below(), Blocks.STONE);
                    player.level().setBlock(pos, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE,
                            index == 4 ? RailShape.ASCENDING_EAST : RailShape.EAST_WEST), 2);
                }
                buy(TOW, 1);
                lead = cart(track.east(2));
                tow(track.east(10).above(), lead);
            }
            case 118 -> {
                check(lead.getY() >= base.getY() + 1 && lead.getX() > base.getX() + 9, "slope " + lead.position());
                lead.discard();
                buy(TOW, 2);
                var track = base.south(9).above();
                lead = cart(track.east(6));
                rear = cart(track.east(5));
                tow(track.east(10), lead);
            }
            case 139 -> {
                check(lead.getX() > rear.getX() && rear.getX() > base.getX() + 7, "train " + rear.position());
                buy(TOW, 3);
                var shaft = base.south(7);
                place(shaft.below(), Blocks.STONE);
                place(shaft.east().above(4), Blocks.STONE);
                lead = cart(shaft);
                tow(shaft.east().above(4), lead);
            }
            case 176 -> {
                check(lead.getY() >= base.getY() + 4.9 && lead.getItem(0).is(Items.DIAMOND), "lift " + lead.position());
                LogUtils.getLogger().info("T06 PASS at tick {}: wire pull and delivery, fuel, pantry, samples, storm, slope, train, lift", ticks);
                server.halt(false);
            }
        }
    }

    private static MinecartChest cart(BlockPos start) {
        var cart = new MinecartChest(player.level(), start.getX() + .5, start.getY() + .1, start.getZ() + .5);
        cart.setItem(0, new ItemStack(Items.DIAMOND));
        check(player.level().addFreshEntity(cart), "cart");
        return cart;
    }

    private static void tow(BlockPos end, MinecartChest cart) {
        var fuel = stack("biodiesel_bucket");
        hands(fuel, ItemStack.EMPTY);
        tap(end);
        hands(new ItemStack(Items.LEAD), fuel);
        player.teleportTo(cart.getX(), cart.getY(), cart.getZ() - 2);
        check(MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, cart)) && fuel.isEmpty(), "tow cost");
    }

    private static void form(BlockPos pos, blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock template) {
        var origin = pos.subtract(template.getMasterFromOriginOffset());
        for (var piece : template.getStructure(player.level())) player.level().setBlock(origin.offset(piece.pos()), piece.state(), 2);
        check(template.createStructure(player.level(), origin.offset(template.getTriggerOffset()), Direction.SOUTH, player), "formation");
        EngineerProgress.establishOwner(player.level().getBlockEntity(pos), player);
    }

    @SuppressWarnings("unchecked")
    private static void signals() {
        var oven = base.north(4);
        form(oven, IEMultiblocks.COKE_OVEN);
        var context = ((IMultiblockBE<CokeOvenLogic.State>) player.level().getBlockEntity(oven)).getHelper().getContext();
        var state = context.getState();
        var logic = new CokeOvenLogic();
        state.getInventory().setStackInSlot(0, new ItemStack(Items.OAK_LOG));
        for (int tick = 0; tick < 5000 && state.getTank().isEmpty(); tick++) logic.tickServer(context);
        check(state.getInventory().getStackInSlot(1).is(Items.CHARCOAL) && EngineerProgress.has(player, "work/coke_oven"), "charcoal XP");
        denied(player, COKE);
        state.getTank().drain(4000, FluidAction.EXECUTE);
        state.getInventory().setStackInSlot(1, ItemStack.EMPTY);
        state.getInventory().setStackInSlot(0, new ItemStack(Items.COAL));
        for (int tick = 0; tick < 5000 && state.getTank().isEmpty(); tick++) logic.tickServer(context);
        check(!state.getTank().isEmpty() && FieldKit.is(state.getInventory().getStackInSlot(1), "coal_coke"), "paid coke");
        buy(COKE, 1);
        for (var pos : List.of(oven.east(3), oven.east(5))) {
            place(pos, Blocks.OAK_FENCE);
            hands(new ItemStack(Items.BRUSH), stack("creosote_bucket"));
            check(tap(pos).contains("lit") && player.getOffhandItem().is(Items.BUCKET), "payment");
            check(player.level().getBlockState(pos.above()).is(Blocks.TORCH), "signal light");
        }
        buy(COKE, 2);
        hands(new ItemStack(Items.FLINT_AND_STEEL), ItemStack.EMPTY);
        check(tap(oven.east(5)).contains("Fuse"), "reverse");
        buy(COKE, 3);
        player.serverLevel().setWeatherParameters(0, 1200, true, true);
        hands(new ItemStack(Items.FLINT_AND_STEEL), new ItemStack(Items.COMPASS));
        check(tap(oven.east(3)).contains("rain"), "chase");
    }

    private static void harvest(ClocheBlockEntity cloche) {
        cloche.tank.fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE);
        for (int slot = 3; slot < 7; slot++) cloche.getInventory().set(slot, ItemStack.EMPTY);
        for (int tick = 0; tick < 5000 && cloche.getInventory().get(3).isEmpty(); tick++) {
            cloche.energyStorage.receiveEnergy(500, false);
            cloche.tickServer();
        }
        check(!cloche.getInventory().get(3).isEmpty(), "harvest");
    }

    private static void crops() {
        var pos = base.south(3);
        place(pos, BuiltInRegistries.BLOCK.get(EngineerProgress.id("cloche")));
        place(pos.east(3), Blocks.CHEST);
        var chest = (ChestBlockEntity) player.level().getBlockEntity(pos.east(3));
        var cloche = (ClocheBlockEntity) player.level().getBlockEntity(pos);
        var plants = cloche.getInventory();
        plants.set(0, new ItemStack(Items.DIRT));
        plants.set(1, new ItemStack(Items.WHEAT_SEEDS));
        harvest(cloche);
        buy(SEED, 1);
        hands(new ItemStack(Items.BOOK), ItemStack.EMPTY);
        tap(pos);
        tap(pos.east(3));
        for (int rank = 1; rank <= 3; rank++) {
            chest.setItem(0, new ItemStack(Items.WHEAT_SEEDS));
            chest.setItem(1, new ItemStack(Items.DIRT));
            if (rank == 1) {
                plants.set(0, ItemStack.EMPTY);
                plants.set(1, ItemStack.EMPTY);
            } else {
                buy(SEED, rank);
                plants.set(1, new ItemStack(Items.CARROT));
            }
            if (rank == 3) {
                hands(new ItemStack(Items.BOOK), new ItemStack(Items.WHEAT));
                tap(pos.east(3));
                chest.setItem(2, new ItemStack(Items.WHEAT, 16));
            }
            hands(new ItemStack(Items.PAPER), ItemStack.EMPTY);
            tap(pos);
            if (rank == 3) {
                harvest(cloche);
                check(plants.get(1).is(Items.CARROT), "pantry full");
                chest.removeItem(2, 1);
            }
            if (rank >= 2) harvest(cloche);
            check(plants.get(1).is(Items.WHEAT_SEEDS) && (rank == 1 || chest.getItem(0).is(Items.CARROT)), "plant pair " + rank);
        }
    }

    private static ItemStack sample(BlockPos pos) {
        place(pos.below(), Blocks.STONE);
        place(pos, BuiltInRegistries.BLOCK.get(EngineerProgress.id("sample_drill")));
        var drill = (SampleDrillBlockEntity) player.level().getBlockEntity(pos);
        drill.energyStorage.receiveEnergy(8000, false);
        drill.interact(Direction.UP, player, InteractionHand.MAIN_HAND, ItemStack.EMPTY, .5f,.5f,.5f);
        for (int tick = 0; tick < 2000 && drill.sample.isEmpty(); tick++) {
            drill.energyStorage.receiveEnergy(8000, false);
            drill.tickServer();
        }
        var result = drill.sample.copy();
        check(!result.isEmpty(), "sample");
        drill.interact(Direction.UP, player, InteractionHand.MAIN_HAND, ItemStack.EMPTY, .5f,.5f,.5f);
        return result;
    }

    private static void survey() {
        var level = player.serverLevel();
        var pos = base.south(5);
        ExcavatorHandler.addVein(level.dimension(), new MineralVein(new ColumnPos(pos.getX(), pos.getZ()),
                MineralMix.RECIPES.getRecipes(level).iterator().next().getId(), 5));
        var map = MapItem.create(level, 0, 0, (byte) 0, true, false);
        hands(sample(pos), map);
        buy(CORE, 1);
        tap(pos);
        check(map.getTag().getList("Decorations", 10).size() == 1 && map.getTagElement("display").getList("Lore", 8).size() == 1, "first sample pin and lore");
        buy(CORE, 2);
        hands(sample(pos.east(10)), map);
        check(tap(pos.east(10)).contains("edge") && map.getTag().getList("Decorations", 10).size() == 3, "map pins");
        buy(CORE, 3);
        hands(map, stack("hammer"));
        check(tap(pos).contains("efficiency"), "wheel preview");
    }

    private static BlockPos charger;

    @SuppressWarnings("unchecked")
    private static void generator() {
        var pos = base.east(10).north(6);
        form(pos, IEMultiblocks.DIESEL_GENERATOR);
        var context = ((IMultiblockBE<DieselGeneratorLogic.State>) player.level().getBlockEntity(pos)).getHelper().getContext();
        charger = context.getLevel().toAbsolute(new BlockPos(1, 2, 4));
        place(charger, BuiltInRegistries.BLOCK.get(EngineerProgress.id("charging_station")));
        var station = (ChargingStationBlockEntity) player.level().getBlockEntity(charger);
        context.getState().tank.fill(FluidUtil.getFluidContained(stack("biodiesel_bucket")).orElseThrow(), FluidAction.EXECUTE);
        new DieselGeneratorLogic().tickServer(context);
        check(station.energyStorage.getEnergyStored() > 0 && context.getState().tank.getFluidAmount() < 1000, "diesel load");
        station.inventory.set(0, stack("railgun"));
        station.energyStorage.receiveEnergy(32000, false);
        for (int tick = 0; tick < 10; tick++) station.tickServer();
        place(charger.above(), Blocks.LIGHTNING_ROD);
    }

    private static net.minecraft.world.entity.LightningBolt bolt(BlockPos pos) {
        var bolt = EntityType.LIGHTNING_BOLT.create(player.level());
        bolt.moveTo(Vec3.atBottomCenterOf(pos));
        check(player.level().addFreshEntity(bolt), "bolt");
        bolt.discard();
        return bolt;
    }

    private static void shots() {
        for (int rank = 1; rank <= 3; rank++) {
            buy(STRIKE, rank);
            hands(stack("stick_iron"), ItemStack.EMPTY);
            tap(charger);
            bolt(charger.above(2));
            check(tap(charger).contains("ready"), "strike");
            var shot = RailgunItem.fireProjectile(stack("railgun"), player.level(), player, player.getMainHandItem().split(1));
            if (rank == 3) {
                var ground = charger.east(3);
                place(ground, Blocks.STONE);
                ForgeEventFactory.onProjectileImpact((net.minecraft.world.entity.projectile.Projectile) shot,
                        new BlockHitResult(Vec3.atCenterOf(ground), Direction.UP, ground, false));
                check(shot.isRemoved() && bolt(ground.east(5)).blockPosition().equals(ground.above()), "rod");
                break;
            }
            var target = EntityType.ZOMBIE.create(player.level());
            var armor = EntityType.ZOMBIE.create(player.level());
            target.moveTo(Vec3.atCenterOf(charger.above(3)));
            armor.moveTo(target.position().add(2, 0, 0));
            armor.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            player.level().addFreshEntity(target);
            player.level().addFreshEntity(armor);
            target.hurt(blusunrize.immersiveengineering.common.util.IEDamageSources.causeRailgunDamage(
                    (blusunrize.immersiveengineering.common.entities.RailgunShotEntity) shot, player), 1);
            check(target.getHealth() < 15 && (armor.getHealth() < 20) == (rank >= 2), "electric damage " + rank);
            target.discard();
            armor.discard();
            shot.discard();
        }
        enabled(STRIKE, false);
        hands(stack("stick_iron"), ItemStack.EMPTY);
        check(!StormRailgun.tap(player, (ChargingStationBlockEntity) player.level().getBlockEntity(charger)), "disabled");
    }

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("T06 gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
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
        LogUtils.getLogger().info("T06 tap {}: {}", pos, messages);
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
