package art.arcane.auramtechprogression.compat.draconicevolution;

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
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.brandon3055.draconicevolution.api.capability.DECapabilities;
import com.brandon3055.draconicevolution.api.modules.entities.ShieldControlEntity;
import com.brandon3055.draconicevolution.api.modules.lib.StackModuleContext;
import com.brandon3055.draconicevolution.blocks.tileentity.TileEnergyCore;
import com.brandon3055.draconicevolution.blocks.tileentity.TileFusionCraftingCore;
import com.brandon3055.draconicevolution.blocks.tileentity.TileFusionCraftingInjector;
import com.brandon3055.draconicevolution.init.DEModules;
import com.brandon3055.draconicevolution.items.tools.DislocatorAdvanced;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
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

import static com.brandon3055.draconicevolution.init.DEContent.*;

@Mod.EventBusSubscriber(modid = "auramtechprogression")
public final class DraconicFixture {
    private static final Id SKILL = Id.parse("auram:draconic");
    private static final List<String> messages = new ArrayList<>();
    private static ServerPlayer player;
    private static ServerPlayer visitor;
    private static BlockPos base;
    private static int ticks;

    @Mod.EventBusSubscriber(modid = "auramtechprogression", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Bootstrap {
        @SubscribeEvent
        public static void setup(FMLCommonSetupEvent event) {
            if (Boolean.getBoolean("auram.testDraconic") && !ModList.get().isLoaded("auram")) {
                event.enqueueWork(() -> {
                    AuramProgression.registerNetworks();
                    AuramProgression.install();
                });
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (!Boolean.getBoolean("auram.testDraconic") || event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        try {
            if (player != null) player.connection.tick();
            if (visitor != null) visitor.connection.tick();
            switch (++ticks) {
                case 5 -> {
                    player = join(server, "Draconic");
                    visitor = join(server, "Neighbor");
                    base = new BlockPos(3, player.blockPosition().getY(), 6);
                }
                case 35 -> {
                    for (var actor : List.of(player, visitor)) {
                        var profile = (EnginePlayerProfile) AuramAdapt.profile(actor);
                        AuramSkills.assign(actor, DraconicProgress.SKILL);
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
            LogUtils.getLogger().error("T03 FAIL at tick " + ticks, error);
            server.halt(false);
        }
    }

    private static ServerPlayer join(MinecraftServer server, String name) {
        var actor = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.randomUUID(), name));
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void send(Packet<?> packet, PacketSendListener listener) {
                if (actor == player && packet instanceof ClientboundSystemChatPacket chat) {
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

    private static final Id FUSION = Id.parse("auram:draconic/fusion_timing");
    private static final Id BOW = Id.parse("auram:draconic/efficient_release");
    private static final Id SHIELD = Id.parse("auram:draconic/shield_recovery");
    private static final Id PEARL = Id.parse("auram:draconic/pearl_reserve");
    private static final Id LINK = Id.parse("auram:draconic/efficient_link");

    private static void setUp() {
        base = base.above(8);
        for (var pos : BlockPos.betweenClosed(base.offset(-8, -1, -8), base.offset(8, 5, 12))) {
            player.level().setBlockAndUpdate(pos, (pos.getY() < base.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        }
        player.teleportTo(3.5, base.getY(), 4.5);
        visitor.teleportTo(7.5, base.getY(), 4.5);
        for (Id perk : List.of(FUSION, LINK, BOW, SHIELD, PEARL)) {
            denied(player, perk);
            denied(visitor, perk);
        }
    }

    private static void run(MinecraftServer server) {
        fusion();
        release(FUSION);
        link();
        release(LINK);
        combat();
        travel();
        LogUtils.getLogger().info("T03 PASS all 15 ranks at {}", ticks);
        server.halt(false);
    }

    private static void release(Id perk) {
        check(AuramAdapt.profile(player).unlearn(perk, 0, LearnOptions.paying()).succeeded(), "release " + perk);
    }

    private static void finish(TileFusionCraftingCore core) {
        check(core.isCrafting(), "not crafting");
        for (int step = 0; step < 1200 && core.isCrafting(); step++) {
            for (var injector : core.getInjectors()) injector.setInjectorEnergy(injector.getEnergyRequirement());
            core.tick();
        }
        check(core.getOutputStack().is(WYVERN_CRAFTING_INJECTOR.get().asItem()), "native result " + core.getOutputStack());
        core.setOutputStack(ItemStack.EMPTY);
    }

    private static void fusion() {
        BlockPos center = base.above();
        player.level().setBlockAndUpdate(center, CRAFTING_CORE.get().defaultBlockState());
        var core = (TileFusionCraftingCore) player.level().getBlockEntity(center);
        for (var direction : Direction.Plane.HORIZONTAL) {
            for (int height = 0; height <= 1; height++) {
                player.level().setBlockAndUpdate(center.relative(direction, 4).above(height), BASIC_CRAFTING_INJECTOR.get()
                        .defaultBlockState().setValue(BlockStateProperties.FACING, direction.getOpposite()));
            }
        }
        core.updateInjectors();
        check(core.getInjectors().size() == 8, "injectors " + core.getInjectors());
        List<ItemLike> inputs = List.of(CORE_WYVERN.get(), CORE_DRACONIUM.get(), CORE_DRACONIUM.get(),
                DRACONIUM_BLOCK.get(), Items.DIAMOND, Items.DIAMOND, Items.DIAMOND, Items.DIAMOND);
        for (int index = 0; index < 8; index++) {
            core.getInjectors().get(index).setInjectorStack(new ItemStack(inputs.get(index)));
        }
        core.setCatalystStack(new ItemStack(BASIC_CRAFTING_INJECTOR.get()));
        core.receivePacketFromClient(null, player, 0);
        finish(core);
        buy(FUSION, 1);
        for (int index = 0; index < 8; index++) core.getInjectors().get(index).setInjectorStack(new ItemStack(inputs.get(index)));
        core.setCatalystStack(new ItemStack(BASIC_CRAFTING_INJECTOR.get()));
        for (var item : List.of(Items.PAPER, Items.STICK, Items.PAPER, Items.TORCH)) {
            hands(new ItemStack(item), ItemStack.EMPTY);
            String result = tap(center);
            if (item == Items.TORCH) check(result.contains("Diamond"), result);
        }
        core.setCatalystStack(ItemStack.EMPTY);
        for (var injector : core.getInjectors()) injector.setInjectorStack(ItemStack.EMPTY);
        buy(FUSION, 2);
        hands(new ItemStack(Items.HOPPER), ItemStack.EMPTY);
        tap(center);
        check(core.getCatalystStack().isEmpty(), "free catalyst");
        player.getInventory().add(new ItemStack(BASIC_CRAFTING_INJECTOR.get(), 3));
        for (var item : inputs) if (item != Items.DIAMOND) player.getInventory().add(new ItemStack(item, 3));
        player.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        tap(center);
        check(core.getCatalystStack().isEmpty() && core.getInjectors().stream().allMatch(injector -> injector.getInjectorStack().isEmpty())
                && player.getInventory().countItem(Items.DIAMOND) == 3 && player.getInventory().countItem(BASIC_CRAFTING_INJECTOR.get().asItem()) == 3,
                "incomplete layout leaves supplies untouched");
        player.getInventory().add(new ItemStack(Items.DIAMOND, 9));
        tap(center);
        check(core.getActiveRecipe() != null && !core.isCrafting(), "routed ingredients");
        core.startCraft();
        finish(core);
        buy(FUSION, 3);
        hands(new ItemStack(Items.CLOCK), ItemStack.EMPTY);
        tap(center);
        finish(core);
        tickPlayer();
        finish(core);
        check(player.getInventory().countItem(Items.DIAMOND) == 0, "queue debit");
        LogUtils.getLogger().info("T03 fusion: four native results, 12 diamonds routed");
        player.level().removeBlock(center, false);
    }

    private static void tickPlayer() {
        DraconicField.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }

    private static long power(ItemStack gear) {
        return gear.getCapability(DECapabilities.OP_STORAGE).resolve().orElseThrow().getOPStored();
    }

    private static ItemStack battery(ItemLike item) {
        var gear = new ItemStack(item);
        var cell = DEModules.WYVERN_ENERGY.get().createEntity();
        cell.setPos(0, 3);
        gear.getCapability(DECapabilities.MODULE_HOST_CAPABILITY).resolve().orElseThrow()
                .addModule(cell, new StackModuleContext(gear, player, EquipmentSlot.MAINHAND));
        return gear;
    }

    private static ItemStack charged(ItemLike item) {
        var gear = battery(item);
        gear.getCapability(DECapabilities.OP_STORAGE).resolve().orElseThrow().modifyEnergyStored(1000000);
        return gear;
    }

    private static void link() {
        BlockPos pos = base.east(2);
        player.level().setBlockAndUpdate(pos, ENERGY_CORE.get().defaultBlockState());
        var core = (TileEnergyCore) player.level().getBlockEntity(pos);
        core.linkUUID.set(UUID.randomUUID());
        core.energy.modifyEnergyStored(500000);
        var data = new CompoundTag();
        var module = DEModules.WYVERN_ENERGY_LINK.get().createEntity();
        module.writeToNBT(data);
        data.putUUID("link_id", core.linkUUID.get());
        data.putLong("link_charge", 4000000);
        data.putString("dim", "minecraft:overworld");
        data.putInt("core_x", pos.getX());
        data.putInt("core_y", pos.getY());
        data.putInt("core_z", pos.getZ());
        module.readFromNBT(data);
        var bow = battery(BOW_WYVERN.get());
        hands(bow, ItemStack.EMPTY);
        var context = new StackModuleContext(bow, player, EquipmentSlot.MAINHAND);
        module.tick(context);
        check(power(bow) > 0, "link did not charge " + data + " core=" + core.energy.getOPStored());
        buy(LINK, 1);
        for (int step = 0; step < 10; step++) module.tick(context);
        player.level().setBlockAndUpdate(base, BASIC_CRAFTING_INJECTOR.get().defaultBlockState());
        var target = (TileFusionCraftingInjector) player.level().getBlockEntity(base);
        target.setEnergyRequirement(50000, 4000);
        long before = power(bow);
        tap(base);
        tickPlayer();
        check(target.getInjectorEnergy() == 2000 && power(bow) == before - 2000, "machine transfer " + target.getInjectorEnergy());
        tap(base);
        buy(LINK, 2);
        visitor.setShiftKeyDown(true);
        var gear = battery(BOW_WYVERN.get());
        visitor.setItemInHand(InteractionHand.MAIN_HAND, gear);
        hands(bow, new ItemStack(Items.REDSTONE));
        tap(base);
        visitor.teleportTo(5.5, base.getY(), 4.5);
        tickPlayer();
        check(power(gear) == 2000, "moving ally");
        tap(base);
        buy(LINK, 3);
        hands(bow, new ItemStack(Items.TORCH));
        tap(base);
        tickPlayer();
        check(power(gear) == 4000, "field");
        enabled(LINK, false);
        tickPlayer();
        check(power(gear) == 4000, "disabled beam");
        enabled(LINK, true);
        player.level().removeBlock(base, false);
        LogUtils.getLogger().info("T03 Lifeline: machine 2000, moving ally 2000, field 2000, off 0");
    }

    private static AbstractArrow shoot(ItemStack bow, ItemLike off, float yaw) {
        hands(bow, new ItemStack(off));
        player.setXRot(0);
        player.setYRot(yaw);
        long before = power(bow);
        int arrows = player.getInventory().countItem(Items.ARROW);
        bow.getItem().releaseUsing(bow, player.level(), player, bow.getUseDuration() - 40);
        check(power(bow) < before && player.getInventory().countItem(Items.ARROW) == arrows - 1, "bow payment");
        return player.level().getEntitiesOfClass(AbstractArrow.class, player.getBoundingBox().inflate(9)).stream()
                .max(java.util.Comparator.comparingInt(AbstractArrow::getId)).orElseThrow();
    }

    private static void combat() {
        var bow = charged(BOW_WYVERN.get());
        player.getInventory().add(new ItemStack(Items.ARROW, 16));
        shoot(bow, Items.STRING, 45).discard();
        buy(BOW, 1);
        var first = shoot(bow, Items.STRING, 45);
        check(first.getDeltaMovement().length() == 0, "hanging arrow");
        var zombie = new Zombie(player.level());
        zombie.setPos(first.position().add(1, -1, 0));
        player.level().addFreshEntity(zombie);
        tickPlayer();
        check(first.getDeltaMovement().x > 1, "ambush");
        first.discard();
        buy(BOW, 2);
        var aimed = shoot(bow, Items.STRING, 45);
        zombie.setPos(player.position().add(1, 0, 0));
        check(MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player, zombie)) && aimed.getDeltaMovement().x > 1, "mark");
        aimed.discard();
        buy(BOW, 3);
        var left = shoot(bow, Items.TRIPWIRE_HOOK, 45);
        var right = shoot(bow, Items.TRIPWIRE_HOOK, -45);
        zombie.setPos(left.position().lerp(right.position(), .5).add(0, -1, 0));
        tickPlayer();
        check(left.getDeltaMovement().x > 1 && right.getDeltaMovement().x < -1, "tripline");
        left.discard();
        right.discard();
        enabled(BOW, false);
        var normal = shoot(bow, Items.STRING, 45);
        check(normal.getDeltaMovement().length() > 1, "bow disabled");
        normal.discard();
        LogUtils.getLogger().info("T03 Dragon's Eye: paid arrows, ambush, mark, two-shot crossing and disabled");

        var chest = charged(CHESTPIECE_WYVERN.get());
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        var host = chest.getCapability(DECapabilities.MODULE_HOST_CAPABILITY).resolve().orElseThrow();
        var context = new StackModuleContext(chest, player, EquipmentSlot.CHEST);
        var shield = (ShieldControlEntity) DEModules.WYVERN_SHIELD_CONTROL.get().createEntity();
        var capacity = DEModules.WYVERN_SHIELD_CAPACITY.get().createEntity();
        capacity.setPos(2, 0);
        host.addModule(shield, context);
        host.addModule(capacity, context);
        for (int step = 0; step < 5000 && shield.getShieldPoints() < 18; step++) shield.tick(context);
        var hit = player.damageSources().mobAttack(zombie);
        check(shield.getShieldPoints() >= 16, "shield charge " + shield.getShieldPoints());
        shield.tryBlockDamage(new LivingAttackEvent(player, hit, 4));
        check(!DraconicProgress.has(player, "tool/shield"), "premature recovery");
        shield.setShieldCoolDown(0);
        shield.tick(context);
        buy(SHIELD, 1);
        shield.tryBlockDamage(new LivingAttackEvent(player, hit, 4));
        long before = power(chest);
        hands(new ItemStack(Items.REDSTONE), ItemStack.EMPTY);
        zombie.setPos(player.position().add(1, 0, 0));
        tap(base);
        check(power(chest) == before - 4000 && zombie.getHealth() < 20, "blast");
        buy(SHIELD, 2);
        shield.tryBlockDamage(new LivingAttackEvent(player, hit, 4));
        check(shoot(bow, Items.REDSTONE, 30).getBaseDamage() > normal.getBaseDamage(), "impact shot");
        buy(SHIELD, 3);
        shield.tryBlockDamage(new LivingAttackEvent(player, hit, 4));
        hands(new ItemStack(Items.REDSTONE_BLOCK), ItemStack.EMPTY);
        tap(base);
        for (int shot = 0; shot < 5; shot++) {
            var arrow = new Arrow(player.level(), zombie);
            arrow.setPos(visitor.getEyePosition());
            player.level().addFreshEntity(arrow);
            tickPlayer();
            check(arrow.isRemoved() == (shot < 4), "dome limit " + shot);
        }
        LogUtils.getLogger().info("T03 Impact Battery: recovery, 4000 OP blast, charged arrow, four interceptions");
    }

    private static void travel() {
        var tool = new ItemStack(DISLOCATOR_ADVANCED.get());
        var item = (DislocatorAdvanced) tool.getItem();
        item.setFuel(tool, 4);
        item.setBlinkMode(tool, true);
        player.level().setBlockAndUpdate(base.south(7).above(), Blocks.STONE.defaultBlockState());
        Vec3 origin = player.position();
        for (int rank = 0; rank <= 3; rank++) {
            if (rank > 0) buy(PEARL, rank);
            player.teleportTo(origin.x, origin.y, origin.z);
            hands(tool, ItemStack.EMPTY);
            player.setShiftKeyDown(false);
            player.getCooldowns().removeCooldown(item);
            player.setYRot(0);
            player.setXRot(0);
            item.use(player.level(), player, InteractionHand.MAIN_HAND);
            check(player.position().distanceToSqr(origin) > 4, "blink");
            if (rank == 0) continue;
            BlockPos exit = player.blockPosition();
            if (rank == 2) {
                var drop = new ItemEntity(player.level(), origin.x, origin.y, origin.z, new ItemStack(Items.EMERALD));
                player.level().addFreshEntity(drop);
                hands(tool, new ItemStack(Items.HOPPER));
                tap(exit);
                check(drop.isRemoved() && player.getInventory().countItem(Items.EMERALD) == 1, "fetch");
            }
            if (rank == 3) {
                int before = item.getFuel(tool);
                hands(tool, new ItemStack(Items.ENDER_PEARL));
                tap(exit);
                check(item.getFuel(tool) == before - 1, "pearl payment");
            }
            hands(tool, ItemStack.EMPTY);
            tap(exit);
            check(player.position().distanceToSqr(origin) < .1, "return");
            if (rank == 3) {
                visitor.teleportTo(exit.getX() + .5, exit.getY(), exit.getZ() + .5);
                visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_PEARL));
                MinecraftForge.EVENT_BUS.post(new LeftClickBlock(visitor, exit, Direction.UP, LeftClickBlock.Action.START));
                check(visitor.position().distanceToSqr(origin) < .1, "companion");
            }
        }
        LogUtils.getLogger().info("T03 Return Rift: four blinks, return, pickup and companion");
    }

    private static void denied(ServerPlayer actor, Id perk) {
        var profile = AuramAdapt.profile(actor);
        long knowledge = profile.skill(SKILL).knowledge();
        var result = profile.learn(perk, 1, LearnOptions.paying());
        LogUtils.getLogger().info("T03 gate: {} knowledge {} power {}/{}", result.status(), knowledge, profile.power(), profile.maxPower());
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
        LogUtils.getLogger().info("T03 tap {}: {}", pos, messages);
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
