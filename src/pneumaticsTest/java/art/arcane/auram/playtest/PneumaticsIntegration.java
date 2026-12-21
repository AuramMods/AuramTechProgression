package art.arcane.auram.playtest;

import art.arcane.adapt.api.player.LearnOptions;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.weather.OverworldWeather;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.VisibilityAccess;
import art.arcane.auramprogression.visibility.VisibilityFields;
import art.arcane.auramprogression.visibility.VisibilityShape;
import art.arcane.auramtechprogression.compat.pneumatics.AirChisel;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsMachines;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsProgress;
import art.arcane.auramtechprogression.compat.pneumatics.RescueDrone;
import com.mojang.logging.LogUtils;
import me.desht.pneumaticcraft.api.PNCCapabilities;
import me.desht.pneumaticcraft.common.block.entity.ChargingStationBlockEntity;
import me.desht.pneumaticcraft.common.block.entity.ManualCompressorBlockEntity;
import me.desht.pneumaticcraft.common.block.entity.PressureTubeBlockEntity;
import me.desht.pneumaticcraft.common.block.entity.UVLightBoxBlockEntity;
import me.desht.pneumaticcraft.common.drone.ai.DroneEntityAIInventoryExport;
import me.desht.pneumaticcraft.common.drone.progwidgets.ProgWidgetInventoryExport;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import me.desht.pneumaticcraft.common.inventory.ChargingStationMenu;
import me.desht.pneumaticcraft.common.inventory.UVLightBoxMenu;
import me.desht.pneumaticcraft.common.item.GPSToolItem;
import me.desht.pneumaticcraft.common.pneumatic_armor.CommonArmorHandler;
import me.desht.pneumaticcraft.common.pneumatic_armor.CommonUpgradeHandlers;
import me.desht.pneumaticcraft.common.pneumatic_armor.JetBootsStateTracker;
import me.desht.pneumaticcraft.common.tubemodules.SafetyValveModule;
import me.desht.pneumaticcraft.common.util.UpgradableItemUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

import static art.arcane.auram.playtest.Playtest.*;
import static net.minecraft.world.InteractionHand.*;
import static net.minecraft.world.entity.EquipmentSlot.FEET;
import static net.minecraft.world.entity.EquipmentSlot.HEAD;

public final class PneumaticsIntegration implements Playtest.Scenario {
    private static final Id SKILL = Id.parse("auram:pneumatics");
    private static final Id VENT = Id.parse("auram:pneumatics/pump_technique");
    private static final Id HOSE = Id.parse("auram:pneumatics/charge_coupler");
    private static final Id CHISEL = Id.parse("auram:pneumatics/efficient_drill");
    private static final Id PRINT = Id.parse("auram:pneumatics/photolithography");
    private static final Id DRONE = Id.parse("auram:pneumatics/propeller_trim");
    private static final Id TURN = Id.parse("auram:pneumatics/boot_regulation");
    private static final BlockPos BASE = new BlockPos(8, 185, 8);
    private static final BlockPos BENCH = BASE.south(3);
    private final List<String> messages = new ArrayList<>();
    private ServerPlayer pilot;
    private ServerPlayer ally;
    private ServerLevel level;
    private Zombie observer;
    private ItemEntity item;
    private Arrow arrow;
    private int start;
    private int rank;

    @Override
    public boolean tick(MinecraftServer server, int ticks) throws Exception {
        if (ticks == 5) {
            pilot = join(server, "AirPilot", packet -> {
                if (packet instanceof ClientboundSystemChatPacket chat) messages.add(chat.content().getString());
            });
            ally = join(server, "AirBuddy", packet -> {});
        }
        if (ticks < 30 || profile(pilot) == null || profile(ally) == null) return false;
        if (start == 0) {
            if (!(enterOverworld(pilot) & enterOverworld(ally))) return false;
            level = server.overworld();
            for (var pos : BlockPos.betweenClosed(BASE.offset(-7, -1, -5), BASE.offset(10, 5, 7))) {
                level.setBlock(pos, (pos.getY() < BASE.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
            }
            pilot.teleportTo(8.5, 185, 8.5);
            ally.teleportTo(12.5, 185, 8.5);
            AuramSkills.assign(pilot, PneumaticsProgress.SKILL);
            for (var power : List.of(VENT, HOSE, CHISEL, PRINT, DRONE, TURN)) locked(pilot, SKILL, power);
            start = ticks + 50;
        }
        if (ticks < start) return false;
        int elapsed = ticks - start;
        if (elapsed == 0) {
            if (++rank == 1) compressor();
            vent();
        }
        if (elapsed == 1) {
            check((Math.abs(item.getDeltaMovement().z) > .2) == (rank >= 2), "Item sweep " + rank);
            check((Math.abs(arrow.getDeltaMovement().z) > .2) == (rank >= 2), "Arrow sweep " + rank);
            item.discard();
            arrow.discard();
        }
        if (rank == 3 && elapsed > 0 && elapsed % 4 == 0) phase(VENT, AdaptActions.Phase.HOLD);
        if (elapsed == 19) check(observer.hasLineOfSight(ally) && air(pilot.getMainHandItem()) == 15, "Prepaid jet");
        if (elapsed != 21) return false;
        if (rank == 3) {
            check(observer.hasLineOfSight(ally) && air(pilot.getMainHandItem()) == 5, "10 mL renewal");
            phase(VENT, AdaptActions.Phase.STOP);
        }
        check(!observer.hasLineOfSight(ally), "Smoke returns " + rank);
        VisibilityFields.stop(ally, VisibilityShape.Kind.ASH);
        if (rank < 3) {
            start = ticks + 5;
            return false;
        }
        refund(VENT);
        hose();
        chisel();
        pressure();
        rescue();
        boots();
        return true;
    }

    private void phase(Id power, AdaptActions.Phase phase) throws Exception {
        var input = AdaptActions.class.getDeclaredMethod("input", ServerPlayer.class, String.class, AdaptActions.Phase.class);
        input.setAccessible(true);
        input.invoke(null, pilot, power.toString(), phase);
    }

    private void tap(Id power, boolean ready) throws Exception {
        level.getServer().getWorldData().overworldData().setGameTime(level.getGameTime() + 5);
        int age = pilot.tickCount;
        pilot.tickCount -= age % 5;
        AdaptActions.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, pilot));
        pilot.tickCount = age;
        if (ready) expectAction(pilot, power.toString());
        press(pilot, power.toString());
    }

    private void toggle(Id power, boolean enabled, int learned) {
        check(profile(pilot).preferences().set(power, "enabled", enabled ? "ON" : "OFF")
                && VisibilityAccess.rank(pilot, SKILL, power) == (enabled ? learned : 0), "Toggle " + power);
    }

    private void refund(Id power) {
        check(profile(pilot).unlearn(power, 0, LearnOptions.paying()).succeeded()
                && VisibilityAccess.rank(pilot, SKILL, power) == 0, "Refund " + power);
        LogUtils.getLogger().info("POWER CHECK {} ranks 1-3, OFF, refund", power);
    }

    private static ItemStack stack(String name) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(PneumaticsProgress.itemId(name)));
    }

    private static ItemStack charged(String name, int amount) {
        var stack = stack(name);
        stack.getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).resolve().orElseThrow().addAir(amount);
        return stack;
    }

    private static int air(ItemStack stack) {
        return stack.getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).resolve().orElseThrow().getAir();
    }

    private void place(BlockPos pos, String name) {
        level.setBlockAndUpdate(pos, ForgeRegistries.BLOCKS.getValue(PneumaticsProgress.itemId(name)).defaultBlockState());
    }

    private void reset() {
        pilot.setYRot(0);
        pilot.setYHeadRot(0);
        pilot.setXRot(0);
        pilot.getInventory().clearContent();
        ally.getInventory().clearContent();
        ally.setPos(Vec3.atBottomCenterOf(BASE.east(4)));
        for (var pos : BlockPos.betweenClosed(BENCH.west(4), BENCH.above(3))) level.removeBlock(pos, false);
        for (var drop : level.getEntitiesOfClass(ItemEntity.class, pilot.getBoundingBox().inflate(7))) drop.discard();
    }

    private void compressor() throws Exception {
        reset();
        place(BENCH, "manual_compressor");
        var pump = (ManualCompressorBlockEntity) level.getBlockEntity(BENCH);
        for (int step = 0; step < 110 && pump.pumpCycleProgress < 100; step++) {
            check(!PneumaticsProgress.has(pilot, "air/manual_cycle"), "Early compressor credit");
            pump.ticksUntilNextPumpStep = 0;
            pump.onPumpCycleStep(pilot);
        }
        check(pump.getPressure() > 0 && PneumaticsProgress.has(pilot, "air/manual_cycle"), "Manual cycle");
        AuramSkills.assign(ally, ResourceLocation.parse("auram:pyrosmith"));
        var embers = Class.forName("art.arcane.aurammagicprogression.compat.embers.EmbersProgress");
        embers.getMethod("discover", ServerPlayer.class).invoke(null, ally);
        var skill = Id.parse("auram:pyrosmith");
        var smoke = Id.parse("auram:pyrosmith/ashen_insulation");
        locked(ally, skill, smoke);
        var core = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse("embers:wildfire_core")));
        embers.getMethod("collectedAlchemy", ServerPlayer.class, ItemStack.class).invoke(null, ally, core);
        purchase(ally, skill, smoke, 1);
        observer = new Zombie(level);
        observer.moveTo(Vec3.atBottomCenterOf(BASE.west()));
        observer.setNoAi(true);
    }

    private void vent() throws Exception {
        reset();
        pilot.setYRot(-90);
        purchase(pilot, SKILL, VENT, rank);
        check(observer.hasLineOfSight(ally), "Clear baseline");
        check(VisibilityFields.publish(ally, VisibilityShape.ash(ally.getUUID(), ally.getEyePosition(), 1, level.getGameTime()), () -> true)
                && !observer.hasLineOfSight(ally), "Smoke blocks sight");
        var supply = charged("air_canister", 49);
        pilot.setItemInHand(MAIN_HAND, supply);
        tap(VENT, false);
        check(air(supply) == 49 && !observer.hasLineOfSight(ally), "Insufficient air");
        supply = charged("air_canister", 65);
        pilot.setItemInHand(MAIN_HAND, supply);
        toggle(VENT, false, rank);
        tap(VENT, false);
        check(air(supply) == 65 && !observer.hasLineOfSight(ally), "Disabled vent");
        toggle(VENT, true, rank);
        tap(VENT, true);
        check(air(supply) == 15 && observer.hasLineOfSight(ally), "50 mL jet " + rank);
        var point = pilot.getEyePosition().add(2, 0, 0);
        item = new ItemEntity(level, point.x, point.y, point.z, new ItemStack(Items.APPLE));
        item.setNoGravity(true);
        item.setDeltaMovement(Vec3.ZERO);
        arrow = new Arrow(level, point.x + .5, point.y, point.z);
        arrow.setDeltaMovement(-.3, 0, 0);
        check(level.addFreshEntity(item) && level.addFreshEntity(arrow), "Sweep targets");
    }

    private void hose() throws Exception {
        reset();
        place(BENCH, "charging_station");
        var station = (ChargingStationBlockEntity) level.getBlockEntity(BENCH);
        for (var name : List.of("air_canister", "jackhammer")) {
            var observe = PneumaticsMachines.observe(new ChargingStationMenu(1, pilot.getInventory(), BENCH), pilot);
            station.getPrimaryInventory().insertItem(0, stack(name), false);
            observe.run();
            station.addAir(8000);
            for (int tick = 0; tick < 20; tick++) station.tickServer();
            check(PneumaticsProgress.has(pilot, "air/charged_item")
                    && PneumaticsProgress.has(pilot, "air/charged_tool") == name.equals("jackhammer"), "Charged " + name);
            station.getPrimaryInventory().extractItem(0, 1, false);
        }
        for (int learned = 1; learned <= 3; learned++) {
            reset();
            purchase(pilot, SKILL, HOSE, learned);
            var canister = charged("air_canister", 700);
            pilot.setItemInHand(MAIN_HAND, canister);
            var tool = stack(learned == 1 ? "jackhammer" : "pneumatic_boots");
            if (learned == 1) pilot.setItemInHand(OFF_HAND, tool);
            else {
                ally.setPos(pilot.position().add(0, 0, 4));
                ally.setItemSlot(FEET, tool);
                tap(HOSE, false);
                check(air(canister) == 700, "No consent");
                ally.setItemInHand(MAIN_HAND, new ItemStack(Items.FEATHER));
            }
            toggle(HOSE, false, learned);
            tap(HOSE, false);
            check(air(canister) == 700 && air(tool) == 0, "Disabled hose");
            toggle(HOSE, true, learned);
            if (learned == 3) {
                pilot.setItemInHand(OFF_HAND, new ItemStack(Items.REDSTONE_TORCH));
                tap(HOSE, true);
                pilot.setItemInHand(OFF_HAND, ItemStack.EMPTY);
            }
            tap(HOSE, true);
            check(air(tool) == (learned == 3 ? 200 : 250) && air(canister) + air(tool) == 700, "Hose debit " + learned);
            if (learned >= 2) tap(HOSE, true);
        }
        refund(HOSE);
    }

    private ItemStack hammer() {
        reset();
        var hammer = charged("jackhammer", 1200);
        hammer.getOrCreateTag().putString("DrillBit", "DIAMOND");
        pilot.setItemInHand(MAIN_HAND, hammer);
        return hammer;
    }

    private void chisel() throws Exception {
        var pos = BENCH.above();
        var tool = hammer();
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        check(pilot.gameMode.destroyBlock(pos) && air(tool) < 1200 && PneumaticsProgress.has(pilot, "tools/drilled"), "Paid drill");
        for (int learned = 1; learned <= 3; learned++) {
            purchase(pilot, SKILL, CHISEL, learned);
            tool = hammer();
            var state = (learned == 3 ? Blocks.GRAVEL : Blocks.STONE).defaultBlockState();
            int count = learned == 3 ? 5 : 1;
            for (int side = 0; side < count; side++) level.setBlockAndUpdate(pos.west(side), state);
            level.setBlockAndUpdate(pos.above(), Blocks.BEDROCK.defaultBlockState());
            tap(CHISEL, false);
            check(air(tool) == 1200, "Blocked lift free");
            level.removeBlock(pos.above(), false);
            toggle(CHISEL, false, learned);
            tap(CHISEL, false);
            check(air(tool) == 1200 && level.getBlockState(pos) == state, "Disabled chisel");
            toggle(CHISEL, true, learned);
            tap(CHISEL, true);
            check(air(tool) == 1200 - 100 * count, "Lift debit " + learned);
            for (int side = 0; side < count; side++) {
                var top = pos.west(side).above();
                if (learned == 3) state.tick(level, top, level.random);
                check(level.getBlockState(top) == state && level.isEmptyBlock(top.below()) && AirChisel.held(level, top, state), "Lift " + top);
            }
            if (learned == 3) continue;
            pilot.setXRot(-16);
            if (learned == 2) {
                pilot.setItemInHand(OFF_HAND, new ItemStack(Items.STICK));
                tap(CHISEL, true);
                check(air(tool) == 1050 && level.getBlockState(pos.west().above()) == state, "Slide");
                pilot.setYRot(18);
                pilot.setYHeadRot(18);
                pilot.setItemInHand(OFF_HAND, ItemStack.EMPTY);
            }
            tap(CHISEL, true);
            var lower = learned == 1 ? pos : pos.west();
            check(level.getBlockState(lower) == state && level.isEmptyBlock(lower.above()), "Lower");
        }
        refund(CHISEL);
    }

    private void pressure() throws Exception {
        reset();
        place(BENCH, "uv_light_box");
        var box = (UVLightBoxBlockEntity) level.getBlockEntity(BENCH);
        var observe = PneumaticsMachines.observe(new UVLightBoxMenu(2, pilot.getInventory(), BENCH), pilot);
        box.getPrimaryInventory().insertItem(UVLightBoxBlockEntity.PCB_SLOT, stack("empty_pcb"), false);
        observe.run();
        box.threshold = 1;
        box.addAir(8000);
        for (int tick = 0; tick < 150; tick++) box.tickServer();
        check(PneumaticsProgress.has(pilot, "circuit/printed"), "UV exposure");
        var update = Class.forName("art.arcane.auramtechprogression.compat.pneumatics.PressurePrint")
                .getDeclaredMethod("tick", TickEvent.PlayerTickEvent.class);
        update.setAccessible(true);
        var event = new TickEvent.PlayerTickEvent(TickEvent.Phase.END, pilot);
        var pos = BENCH.above();
        for (int learned = 1; learned <= 3; learned++) {
            reset();
            update.invoke(null, event);
            purchase(pilot, SKILL, PRINT, learned);
            for (int side = 0; side < (learned == 3 ? 2 : 1); side++) {
                place(pos.west(side), "pressure_tube");
                var tube = (PressureTubeBlockEntity) level.getBlockEntity(pos.west(side));
                tube.setModule(Direction.UP, new SafetyValveModule(Direction.UP, tube));
                var board = UVLightBoxBlockEntity.setExposureProgress(stack("empty_pcb"), 100);
                pilot.setItemInHand(MAIN_HAND, board);
                pilot.setYRot(side * 18.435f);
                pilot.setYHeadRot(pilot.getYRot());
                pilot.setXRot(2);
                if (side == 0) {
                    toggle(PRINT, false, learned);
                    messages.clear();
                    tap(PRINT, false);
                    check(!board.isEmpty() && messages.stream().noneMatch(text -> text.contains("leaks")), "Disabled print");
                    toggle(PRINT, true, learned);
                }
                messages.clear();
                tap(PRINT, true);
                check(board.isEmpty() == (learned >= 2) && messages.contains("Pressure Print · 0 leaks"), "Leak trace " + messages);
            }
            var tank = level.getBlockEntity(pos).getCapability(PNCCapabilities.AIR_HANDLER_MACHINE_CAPABILITY).resolve().orElseThrow();
            tank.addAir(tank.getVolume() * 5);
            int age = pilot.tickCount;
            pilot.tickCount -= age % 4;
            update.invoke(null, event);
            pilot.tickCount = age;
            check(Math.abs(tank.getPressure() - (5.25 - learned * .25)) < .01, "Valve pressure " + tank.getPressure());
        }
        refund(PRINT);
    }

    private DroneEntity spawn() {
        var drone = new DroneEntity(level, pilot);
        drone.setPos(pilot.getEyePosition().add(0, -.2, 2));
        check(level.addFreshEntity(drone), "Spawn owned drone");
        drone.getCapability(PNCCapabilities.AIR_HANDLER_CAPABILITY).resolve().orElseThrow().addAir(4000);
        return drone;
    }

    private void rescue() throws Exception {
        reset();
        var worker = spawn();
        level.setBlockAndUpdate(BENCH, Blocks.CHEST.defaultBlockState());
        var chest = level.getBlockEntity(BENCH).getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElseThrow();
        var inv = worker.getInv();
        inv.insertItem(0, new ItemStack(Items.STONE), false);
        var export = new DroneEntityAIInventoryExport(worker, new ProgWidgetInventoryExport()) {
            void transfer() {
                check(isValidPosition(BENCH) && !PneumaticsProgress.has(pilot, "drone/export"), "Simulated export");
                doBlockInteraction(BENCH, 0);
            }
        };
        export.transfer();
        check(chest.getStackInSlot(0).is(Items.STONE) && inv.getStackInSlot(0).isEmpty()
                && PneumaticsProgress.has(pilot, "drone/export"), "Drone export");
        worker.discard();
        for (int learned = 1; learned <= 3; learned++) {
            reset();
            purchase(pilot, SKILL, DRONE, learned);
            var drone = spawn();
            var fuel = drone.getCapability(PNCCapabilities.AIR_HANDLER_CAPABILITY).resolve().orElseThrow();
            int before = fuel.getAir();
            var gps = stack("gps_tool");
            GPSToolItem.setGPSLocation(pilot.getUUID(), gps, BENCH);
            pilot.setItemInHand(MAIN_HAND, gps);
            pilot.setItemInHand(OFF_HAND, learned == 3 ? new ItemStack(Items.LEAD) : charged("air_canister", 500));
            var boots = stack("pneumatic_boots");
            ally.setItemSlot(FEET, boots);
            ally.setItemInHand(MAIN_HAND, new ItemStack(Items.FEATHER));
            ally.setPos(BENCH.getCenter().add(0, learned == 3 ? 1 : 0, 1));
            ally.setOnGround(false);
            ally.setDeltaMovement(0, -.5, 0);
            toggle(DRONE, false, learned);
            tap(DRONE, false);
            RescueDrone.tick(drone, false);
            check(!pilot.getOffhandItem().isEmpty() && fuel.getAir() == before && ally.getDeltaMovement().y == -.5, "Disabled drone");
            toggle(DRONE, true, learned);
            tap(DRONE, true);
            RescueDrone.tick(drone, false);
            check(fuel.getAir() == before - 2, "Flight debit");
            if (learned == 3) check(ally.getDeltaMovement().y > -.5 && ally.fallDistance == 0, "Tow");
            else {
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(BENCH.above()),
                        drop -> drop.getItem().is(stack("air_canister").getItem()));
                check(pilot.getOffhandItem().isEmpty() && drops.size() == 1 && air(boots) == (learned == 2 ? 500 : 0)
                        && air(drops.get(0).getItem()) + air(boots) == 500, "Single canister/docking " + learned);
            }
            drone.discard();
        }
        refund(DRONE);
    }

    private void boots() throws Exception {
        reset();
        pilot.setOnGround(false);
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
        check(armor.isArmorReady(FEET) && armor.getAir(FEET) < 8000 && PneumaticsProgress.has(pilot, "armor/paid_lift"), "Paid lift");
        for (int learned = 1; learned <= 3; learned++) {
            purchase(pilot, SKILL, TURN, learned);
            pilot.setItemInHand(MAIN_HAND, learned == 2 ? new ItemStack(Items.STICK) : ItemStack.EMPTY);
            Vec3 expected = learned == 3 ? gust() : learned == 2 ? new Vec3(-.55, 0, 0) : Vec3.ZERO;
            pilot.setDeltaMovement(0, -.5, 0);
            int before = armor.getAir(FEET);
            toggle(TURN, false, learned);
            tap(TURN, false);
            check(armor.getAir(FEET) == before && pilot.getDeltaMovement().y == -.5, "Disabled turn");
            toggle(TURN, true, learned);
            tap(TURN, true);
            check(armor.getAir(FEET) == before - 5 && pilot.getDeltaMovement().distanceTo(expected) < .02,
                    "Jet " + learned + " " + pilot.getDeltaMovement() + " expected " + expected);
            phase(TURN, AdaptActions.Phase.STOP);
        }
        refund(TURN);
    }

    private Vec3 gust() {
        for (int sample = 0; sample < 128; sample++) {
            var pos = BASE.offset(512 * sample, 65, 0);
            float power = OverworldWeather.windPower(level, pos);
            if (power < 1.3F) continue;
            level.getChunkAt(pos);
            pilot.setPos(Vec3.atBottomCenterOf(pos));
            var wind = OverworldWeather.falloutWind(level, pos).normalize();
            pilot.setYRot((float) Math.toDegrees(Math.atan2(-wind.x, wind.z)));
            return wind.scale(.5 * power);
        }
        throw new AssertionError("No Atmos gust");
    }
}
