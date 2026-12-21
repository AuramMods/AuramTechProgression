package art.arcane.auram.playtest;

import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.dimensions.DimensionProgress;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsProgress;
import com.mojang.logging.LogUtils;
import me.desht.pneumaticcraft.api.PNCCapabilities;
import me.desht.pneumaticcraft.common.drone.ai.DroneEntityAIInventoryExport;
import me.desht.pneumaticcraft.common.drone.progwidgets.ProgWidgetInventoryExport;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import me.desht.pneumaticcraft.common.item.GPSToolItem;
import me.desht.pneumaticcraft.common.pneumatic_armor.CommonArmorHandler;
import me.desht.pneumaticcraft.common.pneumatic_armor.CommonUpgradeHandlers;
import me.desht.pneumaticcraft.common.pneumatic_armor.JetBootsStateTracker;
import me.desht.pneumaticcraft.common.util.UpgradableItemUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;

import static art.arcane.auram.playtest.Playtest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;
import static net.minecraft.world.entity.EquipmentSlot.*;

final class JetRescueIntegration implements Playtest.Scenario {
    private static final Id SKY = Id.parse("auram:heavenly");
    private static final Id WIND = Id.parse("auram:heavenly/crosswind");
    private static final Id AIR = Id.parse("auram:pneumatics");
    private static final Id TURN = Id.parse("auram:pneumatics/boot_regulation");
    private static final Id RESCUE = Id.parse("auram:pneumatics/propeller_trim");
    private static final BlockPos ORIGIN = new BlockPos(8, 185, 8);
    private static final BlockPos LEDGE = ORIGIN.north(8);
    private final boolean gliderFirst = Boolean.parseBoolean(System.getProperty("auram.playtest.gliderFirst", "true"));
    private ServerLevel level;
    private ServerPlayer glider;
    private ServerPlayer pilot;
    private DroneEntity drone;
    private int next;
    private int phase;
    private int sent;
    private int fuel;
    private int lifts;

    @Override
    public boolean tick(MinecraftServer server, int ticks) throws Exception {
        if (ticks == 5) {
            if (gliderFirst) glider = join(server, "GustGlider", packet -> {});
            pilot = join(server, "RescuePilot", packet -> {
                if (packet instanceof ClientboundSetEntityMotionPacket motion && pilot != null
                        && motion.getId() == pilot.getId() && motion.getYa() > 8000) lifts++;
            });
            if (!gliderFirst) glider = join(server, "GustGlider", packet -> {});
        }
        if (ticks < 30 || ticks < next || profile(glider) == null || profile(pilot) == null) return false;
        next = ticks + 5;
        switch (phase) {
            case 0 -> {
                if (!(enterOverworld(glider) & enterOverworld(pilot))) return false;
                level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse("aether:the_aether")));
                for (var pos : BlockPos.betweenClosed(ORIGIN.offset(-4, -3, -12), ORIGIN.offset(4, 5, 5))) {
                    level.setBlock(pos, (pos.getY() == LEDGE.getY() && pos.getZ() <= LEDGE.getZ() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                }
                place(glider, ORIGIN.west());
                place(pilot, ORIGIN);
                next = ticks + 20;
            }
            case 1 -> {
                unlock();
                place(glider, ORIGIN.west());
                place(pilot, ORIGIN);
                glider.setItemSlot(CHEST, new ItemStack(Items.ELYTRA));
                glider.startFallFlying();
                tap(glider, WIND);
                check(glider.getDeltaMovement().horizontalDistance() > 1, "Glider missed its own gust");
                next = ticks + 2;
            }
            case 2 -> {
                check(lifts == 0 && pilot.getDeltaMovement().y <= 0, "Bare feet caught Crosswind");
                place(pilot, ORIGIN);
                boots();
                pilot.setDeltaMovement(Vec3.ZERO);
                next = ticks + 2;
            }
            case 3 -> {
                check(lifts == 1, "Jet Boots received " + lifts + " Crosswind impulses: " + pilot.getDeltaMovement());
                var armor = CommonArmorHandler.getHandlerForPlayer(pilot);
                int before = armor.getAir(FEET);
                pilot.setYRot(180);
                pilot.setItemInHand(MAIN_HAND, new ItemStack(Items.STICK));
                tap(pilot, TURN);
                check(before - armor.getAir(FEET) == 5 && pilot.getDeltaMovement().x > .5, "No paid turn toward ledge");
                JetBootsStateTracker.getTracker(pilot).setJetBootsState(pilot, false, false, false);
                pilot.setDeltaMovement(Vec3.ZERO);
                next = ticks + 12;
            }
            case 4 -> {
                check(lifts == 1, "Gust reused");
                place(pilot, ORIGIN);
                dispatch();
                sent = ticks;
            }
            case 5 -> {
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(LEDGE.above()).inflate(.5),
                        drop -> drop.getItem().is(stack("air_canister").getItem()));
                check(ticks - sent < 320, "No delivery: " + drone.position() + " fuel " + air() + " cargo " + drone.getInv().getStackInSlot(0));
                if (drops.isEmpty()) return false;
                var tank = drops.get(0).getItem().getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).resolve().orElseThrow();
                check(drops.size() == 1 && tank.getAir() == 500 && drone.getInv().getStackInSlot(0).isEmpty(), "Lost or duplicated cargo");
                check(air() < fuel && drone.distanceToSqr(LEDGE.above().getCenter()) <= 5, "Delivery without a flight");
                LogUtils.getLogger().info("PAIR 854 gliderFirst={}, {} lift packet, paid kick, export, blocked and remote pins, delivery: {} ticks, {} mL",
                        gliderFirst, lifts, ticks - sent, fuel - air());
                return true;
            }
        }
        phase++;
        return false;
    }

    private void place(ServerPlayer actor, BlockPos pos) {
        actor.teleportTo(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        actor.setOnGround(false);
        actor.setDeltaMovement(Vec3.ZERO);
    }

    private void unlock() {
        locked(glider, SKY, WIND);
        glider.setItemInHand(MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        var slider = (Mob) ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.parse("aether:slider")).create(level);
        slider.moveTo(Vec3.atBottomCenterOf(ORIGIN.south(3)));
        check(level.addFreshEntity(slider), "Spawn Slider");
        slider.setHealth(1);
        slider.hurt(glider.damageSources().playerAttack(glider), 10000);
        var proof = ResourceLocation.parse("auram:dimensions/heavenly/slider");
        check(!slider.isAlive() && DimensionProgress.completed(glider, proof) && !DimensionProgress.completed(pilot, proof), "Personal Slider kill");
        for (int rank = 1; rank <= 3; rank++) purchase(glider, SKY, WIND, rank);
        AuramSkills.assign(pilot, PneumaticsProgress.SKILL);
        locked(pilot, AIR, TURN);
        locked(pilot, AIR, RESCUE);
    }

    private void boots() {
        var boots = charged("pneumatic_boots", 8000);
        var upgrades = new ItemStackHandler(9);
        upgrades.setStackInSlot(0, stack("jet_boots_upgrade_1"));
        UpgradableItemUtils.setUpgrades(boots, upgrades);
        pilot.setItemSlot(FEET, boots);
        var armor = CommonArmorHandler.getHandlerForPlayer(pilot);
        armor.initArmorInventory(FEET);
        armor.setUpgradeEnabled(HEAD, (byte) CommonUpgradeHandlers.coreComponentsHandler.getIndex(), true);
        for (int tick = 0; tick <= armor.getStartupTime(FEET) + 1; tick++) armor.tickArmorPiece(FEET);
        armor.setUpgradeEnabled(FEET, (byte) CommonUpgradeHandlers.jetBootsHandler.getIndex(), true);
        JetBootsStateTracker.getTracker(pilot).setJetBootsState(pilot, true, true, false);
        CommonUpgradeHandlers.jetBootsHandler.tick(armor, true);
        check(armor.isArmorReady(FEET) && armor.getAir(FEET) < 8000 && PneumaticsProgress.has(pilot, "armor/paid_lift"), "No paid lift");
        purchase(pilot, AIR, TURN, 1);
        purchase(pilot, AIR, TURN, 2);
    }

    private void dispatch() throws Exception {
        drone = new DroneEntity(level, pilot);
        drone.setPos(pilot.getEyePosition().add(0, -.2, -2));
        check(level.addFreshEntity(drone), "Spawn owned drone");
        drone.getCapability(PNCCapabilities.AIR_HANDLER_CAPABILITY).resolve().orElseThrow().addAir(4000);
        var chestPos = ORIGIN.east(2);
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        var chest = level.getBlockEntity(chestPos).getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElseThrow();
        var inv = drone.getInv();
        inv.insertItem(0, new ItemStack(Items.STONE), false);
        var export = new DroneEntityAIInventoryExport(drone, new ProgWidgetInventoryExport()) {
            void transfer() {
                check(isValidPosition(chestPos) && !PneumaticsProgress.has(pilot, "drone/export"), "Simulated export gave credit");
                doBlockInteraction(chestPos, 0);
            }
        };
        export.transfer();
        check(chest.getStackInSlot(0).is(Items.STONE) && inv.getStackInSlot(0).isEmpty()
                && PneumaticsProgress.has(pilot, "drone/export"), "Drone export did not deliver or unlock");
        purchase(pilot, AIR, RESCUE, 1);
        var gps = stack("gps_tool");
        pilot.setItemInHand(MAIN_HAND, gps);
        pilot.setItemInHand(OFF_HAND, charged("air_canister", 500));
        pilot.lookAt(EntityAnchorArgument.Anchor.EYES, drone.getBoundingBox().getCenter());
        pilot.yRotO = pilot.getYRot();
        pilot.xRotO = pilot.getXRot();
        fuel = air();
        GPSToolItem.setGPSLocation(pilot.getUUID(), gps, LEDGE);
        refresh(pilot);
        expectAction(pilot, RESCUE.toString());
        var remote = ORIGIN.north(512);
        check(!level.hasChunkAt(remote), "Expected an unloaded remote pin");
        GPSToolItem.setGPSLocation(pilot.getUUID(), gps, remote);
        press(pilot, RESCUE.toString());
        check(!level.hasChunkAt(remote) && !pilot.getOffhandItem().isEmpty() && inv.getStackInSlot(0).isEmpty() && air() == fuel,
                "Remote pin loaded terrain or dispatched");
        GPSToolItem.setGPSLocation(pilot.getUUID(), gps, LEDGE);
        refresh(pilot);
        expectAction(pilot, RESCUE.toString());
        level.setBlockAndUpdate(LEDGE.above(), Blocks.STONE.defaultBlockState());
        press(pilot, RESCUE.toString());
        check(!pilot.getOffhandItem().isEmpty() && inv.getStackInSlot(0).isEmpty() && air() == fuel, "Dispatched into solid rock");
        level.removeBlock(LEDGE.above(), false);
        tap(pilot, RESCUE);
        check(pilot.getOffhandItem().isEmpty() && !inv.getStackInSlot(0).isEmpty(), "Canister not loaded");
    }

    private int air() {
        return drone.getCapability(PNCCapabilities.AIR_HANDLER_CAPABILITY).resolve().orElseThrow().getAir();
    }

    private ItemStack charged(String name, int amount) {
        var stack = stack(name);
        stack.getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).resolve().orElseThrow().addAir(amount);
        return stack;
    }

    private ItemStack stack(String name) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(PneumaticsProgress.itemId(name)));
    }

    private void refresh(ServerPlayer actor) {
        var clock = level.getServer().getWorldData().overworldData();
        clock.setGameTime(level.getGameTime() + 5);
        int age = actor.tickCount;
        actor.tickCount -= age % 5;
        AdaptActions.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, actor));
        actor.tickCount = age;
    }

    private void tap(ServerPlayer actor, Id action) throws Exception {
        refresh(actor);
        expectAction(actor, action.toString());
        press(actor, action.toString());
    }
}
