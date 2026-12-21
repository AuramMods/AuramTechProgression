package art.arcane.auramtechprogression.compat.forging;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.library.tools.context.ToolHarvestContext;

import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;
import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.*;
import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.Perk.TEMPER;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.*;

public final class MoltenEdge {
    private static final String COAT = "auram.moltenEdge";
    private static final ThreadLocal<ToolHarvestContext> SMELTING = new ThreadLocal<>();
    private record Wall(BlockPos anchor, Direction across, long expiry) {}
    private Wall wall;

    static void dip(ServerPlayer player, BlockPos pos, Direction side) {
        boolean strip = player.isShiftKeyDown();
        if (!permits(player, TEMPER, strip ? 2 : 1, pos, true)) return;
        var tank = player.level().getBlockEntity(pos);
        var tool = player.getMainHandItem();
        if (tank == null || tool.getCount() != 1) return;
        var fluid = tank.getCapability(ForgeCapabilities.FLUID_HANDLER, side).resolve().orElse(null);
        if (fluid == null) return;
        var charge = fluid.drain(90, SIMULATE);
        if (charge.getAmount() != 90 || !charge.getFluid().is(TinkerTags.Fluids.METAL_TOOLTIPS)) return;
        var paid = fluid.drain(charge, EXECUTE);
        if (!paid.isFluidStackIdentical(charge)) { fluid.fill(paid, EXECUTE); return; }
        tool.getOrCreateTag().putInt(COAT, strip ? -16 : 16);
        tell(player, strip ? "16 armor strikes." : "16 smelting charges.");
    }

    private static int left(ItemStack tool) {
        return tool.hasTag() ? tool.getTag().getInt(COAT) : 0;
    }

    public static void harvest(ToolHarvestContext context, ItemStack stack, boolean intact, Runnable drops) {
        var player = context.getPlayer();
        if (!intact || !context.isEffective() || player == null || SMELTING.get() != null) { drops.run(); return; }
        int charges = left(stack);
        if (charges > 0 && stack == player.getMainHandItem() && permits(player, TEMPER, 1, context.getPos(), true)) {
            stack.getOrCreateTag().putInt(COAT, charges - 1);
            SMELTING.set(context);
            try { drops.run(); } finally { SMELTING.remove(); }
        } else drops.run();
        if (!ForgeField.cutting(player)) ForgingProgress.harvest(player, stack);
    }

    static void drop(EntityJoinLevelEvent event) {
        var context = SMELTING.get();
        if (context == null || event.getLevel() != context.getWorld() || !(event.getEntity() instanceof ItemEntity item)
                || !context.getPos().closerToCenterThan(item.position(), 1)) return;
        var stack = item.getItem();
        if (stack.hasTag() || stack.hasCraftingRemainingItem()) return;
        var input = new SimpleContainer(stack.copyWithCount(1));
        var level = event.getLevel();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level).orElse(null);
        if (recipe == null) return;
        var output = recipe.assemble(input, level.registryAccess());
        int total = stack.getCount() * output.getCount();
        if (!output.isEmpty() && total <= output.getMaxStackSize()) item.setItem(output.copyWithCount(total));
    }

    static void strike(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof Monster mob) || event.getAmount() <= 0 || !event.getSource().is(DamageTypes.PLAYER_ATTACK)
                || !(event.getSource().getDirectEntity() instanceof ServerPlayer player) || player.isAlliedTo(mob)) return;
        var tool = player.getMainHandItem();
        int charges = left(tool);
        if (charges >= 0 || !tool.is(TinkerTags.Items.MODIFIABLE) || !permits(player, TEMPER, 2, mob.blockPosition(), true)) return;
        for (var slot : EquipmentSlot.values()) {
            var armor = mob.getItemBySlot(slot);
            if (!slot.isArmor() || armor.isEmpty() || !armor.isDamageableItem()) continue;
            armor.hurtAndBreak(armor.getMaxDamage() + 1, mob, entity -> entity.broadcastBreakEvent(slot));
            tool.getOrCreateTag().putInt(COAT, charges + 1);
            return;
        }
    }

    void cast(ServerPlayer player, BlockPos anchor) {
        var tool = player.getMainHandItem();
        int charges = Math.abs(left(tool));
        var across = player.getDirection().getClockWise();
        if (charges == 0 || wall != null || !clear(player, anchor, across)) return;
        wall = new Wall(anchor, across, player.level().getGameTime() + 20L * charges);
        tool.removeTagKey(COAT);
    }

    private boolean clear(ServerPlayer player, BlockPos anchor, Direction across) {
        for (int index = -2; index <= 2; index++) {
            var pos = anchor.relative(across, index);
            if (!permits(player, TEMPER, 3, pos, true) || !player.level().isEmptyBlock(pos) || !player.level().isEmptyBlock(pos.above())) return false;
        }
        return true;
    }

    void tick(ServerPlayer player) {
        if (wall == null) return;
        var level = player.serverLevel();
        if (level.getGameTime() >= wall.expiry || !clear(player, wall.anchor, wall.across)) { wall = null; return; }
        if (level.getGameTime() % 2 != 0) return;
        for (int index = -2; index <= 2; index++) {
            var pos = wall.anchor.relative(wall.across, index);
            var center = Vec3.atCenterOf(pos);
            level.sendParticles(ParticleTypes.FLAME, center.x, center.y + .5, center.z, 12, .25, .6, .25, .01);
            for (var mob : level.getEntitiesOfClass(Monster.class, new AABB(pos).expandTowards(0, 1, 0))) {
                if (player.isAlliedTo(mob) || !permits(player, TEMPER, 3, mob.blockPosition(), true)) continue;
                mob.setSecondsOnFire(4);
                var away = Vec3.atLowerCornerOf(wall.across.getClockWise().getNormal());
                if (mob.position().subtract(center).dot(away) < 0) away = away.reverse();
                mob.push(away.x * .6, .1, away.z * .6);
            }
        }
    }
}
