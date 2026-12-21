package art.arcane.auramtechprogression.compat.thermal;

import art.arcane.auramtechprogression.compat.field.FieldActions;
import art.arcane.auramtechprogression.mixin.thermodynamics.BurnerAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fml.ModList;

import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.*;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.Perk.*;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress.*;

final class ThermalControls extends FieldActions {
    private static final String COLD = "auram.chilled";
    private static final String HEAT_BANK = "auram.exhaust";
    private static final int RF_PER_TICK = 40;
    private final RailService rail = new RailService();
    private FlowControl flow;

    static void install() {
        install("thermodynamics:field", ThermalControls::new);
        ThermalArc.install();
        RailService.install();
    }

    static void chill(BlockEntity machine) {
        machine.getPersistentData().putBoolean(COLD, true);
        machine.setChanged();
    }

    static void exhaust(BlockEntity machine, int generated) {
        var data = machine.getPersistentData();
        int current = data.getInt(HEAT_BANK);
        int amount = (int) Math.min(HeatReservoir.CAPACITY * RF_PER_TICK, (long) current + generated);
        if (current == amount) return;
        data.putInt(HEAT_BANK, amount);
        machine.setChanged();
    }

    @Override protected void tick(ServerPlayer player) {
        rail.tick(player);
    }

    @Override protected Action action(ServerPlayer player) {
        var hand = player.getMainHandItem();
        var off = player.getOffhandItem();
        var key = BuiltInRegistries.ITEM.getKey(hand.getItem());
        boolean sneak = player.isShiftKeyDown();
        var level = player.serverLevel();
        if (hand.is(Items.SNOWBALL) && rank(player, PROCESS) > 0) {
            var hit = level.clip(new ClipContext(player.getEyePosition(), player.getEyePosition().add(player.getLookAngle().scale(player.getBlockReach())),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
            if (hit.getType() == HitResult.Type.MISS) return null;
            var pos = hit.getBlockPos();
            return new Action("Cold Snap: charge, freeze or shatter", () -> cold(player, pos));
        }
        if (HeatReservoir.accepts(off) && rank(player, HEAT) > 0) {
            if (sneak && hand.isEdible()) return new Action("Heat Exchange: cook one", () -> cook(player));
            if (entity(player) instanceof AbstractMinecart cart && rank(player, HEAT) >= 3)
                return new Action("Launch cart: all " + HeatReservoir.stored(off) + " ticks", () -> RailService.launch(player, cart));
            var hit = block(player, false);
            if (hit != null && permitted(player, hit.getBlockPos(), true)) {
                var machine = level.getBlockEntity(hit.getBlockPos());
                if (machine instanceof BurnerAccess || machine != null && machine.getPersistentData().contains(HEAT_BANK))
                    return new Action("Heat Exchange: bank or fuel burner", () -> exchange(player, hit.getBlockPos()));
            }
        }
        if (key.equals(id("flux_drill")) || key.equals(id("flux_saw"))) {
            if (rank(player, DRIVE) == 0) return null;
            if (entity(player) instanceof Monster target && rank(player, DRIVE) >= 2)
                return new Action("Flux Arc: shock for 200 RF", () -> ThermalArc.shock(player, target));
            var hit = block(player, false);
            if (hit != null) return new Action("Flux Arc: light or jump-start for 200 RF", () -> ThermalArc.discharge(player, hit.getBlockPos()));
        }
        if (hand.is(Items.LEAD)) return rail.hose(player);
        if (key.equals(id("watering_can")) && rank(player, WATER) > 0) {
            if (entity(player) instanceof AbstractMinecart cart) return new Action("Rain Rail: select parked tank", () -> rail.bind(player, cart));
            var hit = block(player, false);
            if (hit != null) return new Action("Rain Rail: mark strip, 100 mB per crop", () -> rail.strip(player, hit.getBlockPos()));
        }
        if (key.equals(id("wrench")) && ModList.get().isLoaded("thermal_dynamics") && rank(player, PUMP) > 0) {
            var hit = block(player, false);
            if (hit != null) return new Action(sneak ? "Flush or mark second tank" : "Reverse Servo or mark drum", () -> {
                if (flow == null) flow = new FlowControl();
                flow.use(player, hit.getBlockPos(), hit.getDirection());
            });
        }
        return null;
    }

    static void cold(ServerPlayer player, BlockPos pos) {
        if (!permits(player, PROCESS, 1, pos, true)) return;
        var ball = player.getMainHandItem();
        if (!ball.is(Items.SNOWBALL) || ball.getCount() != 1) { tell(player, "Hold one snowball."); return; }
        var machine = player.level().getBlockEntity(pos);
        if (machine != null && operator(machine) == player && machine.getPersistentData().getBoolean(COLD)) {
            if (ball.getTag() != null && ball.getTag().getBoolean(COLD)) return;
            machine.getPersistentData().remove(COLD);
            machine.setChanged();
            ball.getOrCreateTag().putBoolean(COLD, true);
            tell(player, "One charge ready.");
        } else if (ThermalArc.shatter(player, pos)) {
            tell(player, "Ice shattered.");
        } else if (ball.hasTag() && ball.getTag().getBoolean(COLD) && ThermalArc.freeze(player, pos)) {
            ball.removeTagKey(COLD);
        } else tell(player, "Charge a snowball at your finished Blast Chiller, then aim at water.");
    }

    static void exchange(ServerPlayer player, BlockPos pos) {
        var tank = player.getOffhandItem();
        if (!HeatReservoir.accepts(tank) || !permits(player, HEAT, 1, pos, true)) return;
        var machine = player.level().getBlockEntity(pos);
        int stored = HeatReservoir.stored(tank);
        if (operator(machine) == player && machine.getPersistentData().contains(HEAT_BANK)) {
            int exhaust = machine.getPersistentData().getInt(HEAT_BANK);
            int moved = Math.min(exhaust / RF_PER_TICK, HeatReservoir.CAPACITY - stored);
            if (moved > 0) {
                machine.getPersistentData().putInt(HEAT_BANK, exhaust - moved * RF_PER_TICK);
                machine.setChanged();
                HeatReservoir.set(tank, stored + moved);
            }
            tell(player, "Banked " + moved + " ticks. Reservoir: " + (stored + moved) + "/1600.");
        } else if (machine instanceof BurnerAccess burner && permits(player, HEAT, 2, pos.above(), true)
                && BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(pos.above()).getBlock()).toString().equals("create:fluid_tank")) {
            var fuel = new ItemStack(Items.STICK);
            int cost = ForgeHooks.getBurnTime(fuel, RecipeType.SMELTING);
            if (cost > 0 && stored >= cost && burner.auram$burn(fuel, false, true) && burner.auram$burn(fuel, false, false)) {
                HeatReservoir.set(tank, stored - cost);
                machine.setChanged();
                tell(player, "Burner fed for " + cost + " ticks.");
            }
        }
    }

    static void cook(ServerPlayer player) {
        var stack = player.getMainHandItem();
        var tank = player.getOffhandItem();
        if (!HeatReservoir.accepts(tank) || !stack.isEdible() || stack.hasCraftingRemainingItem()
                || !permits(player, HEAT, 1, player.blockPosition(), false)) return;
        var level = player.serverLevel();
        var input = new SimpleContainer(stack.copyWithCount(1));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level).orElse(null);
        if (recipe == null || recipe.getCookingTime() <= 0) return;
        var output = recipe.assemble(input, level.registryAccess());
        if (output.isEmpty() || !output.isEdible() || HeatReservoir.stored(tank) < recipe.getCookingTime()
                || stack.getCount() > 1 && player.getInventory().getFreeSlot() < 0) {
            tell(player, "Leave a slot free and bank " + recipe.getCookingTime() + " ticks.");
            return;
        }
        HeatReservoir.set(tank, HeatReservoir.stored(tank) - recipe.getCookingTime());
        stack.shrink(1);
        player.getInventory().placeItemBackInInventory(output);
    }
}
