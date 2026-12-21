package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import com.enderio.enderio.content.machines.vat.VatBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.Map;
import java.util.WeakHashMap;

final class FieldDistillery {
    private record Reserve(BlockEntity target, Direction side, ItemEntity can, ItemStack expected) {}
    private static final Map<ServerPlayer, Reserve> reserves = new WeakHashMap<>();

    static boolean tap(ServerPlayer player, BlockEntity machine, Direction face, boolean reserve) {
        int rank = EnderTools.rank(player, machine, Perk.VAT);
        var held = player.getMainHandItem();
        if (rank > 0 && machine instanceof VatBlockEntity vat) {
            var output = vat.getOutputTank();
            var can = FluidUtil.getFluidHandler(held.copyWithCount(1)).orElse(null);
            if (can == null || output.isEmpty()) return false;
            int amount = can.fill(output.getFluid().copy(), FluidAction.EXECUTE);
            if (amount <= 0) return false;
            var drained = output.drain(amount, FluidAction.EXECUTE);
            if (drained.getAmount() != amount) {
                output.fill(drained, FluidAction.EXECUTE);
                return false;
            }
            replace(player, can.getContainer());
            EnderTools.say(player, "Tapped " + amount + " mB.");
            return true;
        }
        if (rank < (reserve ? 3 : 2) || FluidUtil.getFluidContained(held).isEmpty()) return false;
        var tank = machine.getCapability(ForgeCapabilities.FLUID_HANDLER, face).orElse(null);
        if (tank == null) return false;
        if (reserve) {
            var point = Vec3.atCenterOf(machine.getBlockPos()).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.75));
            if (!EnderAdaptations.access(player, Perk.VAT, machine.getBlockPos().relative(face))) return false;
            var can = new ItemEntity(player.level(), point.x, point.y, point.z, held.copyWithCount(1));
            can.setDeltaMovement(Vec3.ZERO);
            can.setTarget(player.getUUID());
            can.setPickUpDelay(40);
            can.setNoGravity(true);
            if (!player.level().addFreshEntity(can)) return false;
            held.shrink(1);
            clear(player);
            reserves.put(player, new Reserve(machine, face, can, can.getItem().copy()));
            EnderTools.say(player, "Reserve ready. Pick it up to cancel.");
        } else {
            if (!dry(tank, held)) {
                EnderTools.say(player, "The tank still has fuel.");
                return true;
            }
            var result = FluidUtil.tryEmptyContainer(held, tank, Integer.MAX_VALUE, null, true);
            if (!result.isSuccess()) return false;
            replace(player, result.getResult());
            EnderTools.say(player, "Fuel delivered.");
        }
        return true;
    }

    private static void replace(ServerPlayer player, ItemStack container) {
        var held = player.getMainHandItem();
        held.shrink(1);
        if (held.isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND, container);
        else ItemHandlerHelper.giveItemToPlayer(player, container);
    }

    private static boolean dry(IFluidHandler tank, ItemStack can) {
        var fuel = FluidUtil.getFluidContained(can).orElse(null);
        if (fuel == null) return false;
        for (int index = 0; index < tank.getTanks(); index++) {
            if (tank.isFluidValid(index, fuel) && !tank.getFluidInTank(index).isEmpty()) return false;
        }
        return true;
    }

    static void clear(ServerPlayer player) {
        var reserve = reserves.remove(player);
        if (reserve != null) reserve.can.setNoGravity(false);
    }

    static void tick(ServerPlayer player) {
        var reserve = reserves.get(player);
        if (reserve == null) return;
        if (!reserve.can.isAlive() || !ItemStack.matches(reserve.expected, reserve.can.getItem())
                || reserve.can.level() != player.level() || !reserve.can.blockPosition().closerThan(reserve.target.getBlockPos(), 2)
                || EnderTools.rank(player, reserve.target, Perk.VAT) < 3) {
            clear(player);
            return;
        }
        var tank = reserve.target.getCapability(ForgeCapabilities.FLUID_HANDLER, reserve.side).orElse(null);
        if (reserve.can.tickCount >= 4800) {
            clear(player);
            var unused = reserve.can.getItem().copy();
            reserve.can.discard();
            ItemHandlerHelper.giveItemToPlayer(player, unused);
            EnderTools.say(player, "Unused reserve returned after four minutes.");
            return;
        }
        if (tank != null && !dry(tank, reserve.expected)) return;
        clear(player);
        if (tank == null) return;
        var result = FluidUtil.tryEmptyContainer(reserve.can.getItem(), tank, Integer.MAX_VALUE, null, true);
        if (result.isSuccess()) {
            reserve.can.setItem(result.getResult());
            EnderTools.say(player, "Reserve delivered.");
        } else EnderTools.say(player, "The inlet refused this fuel.");
    }
}
