package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.adapt.api.content.StatLines;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.VisibilityAccess;
import art.arcane.auramprogression.visibility.VisibilityFields;
import art.arcane.auramprogression.visibility.VisibilityShape;
import me.desht.pneumaticcraft.api.PNCCapabilities;
import me.desht.pneumaticcraft.api.tileentity.IAirHandlerItem;
import me.desht.pneumaticcraft.common.item.AbstractAirCanisterItem;
import me.desht.pneumaticcraft.common.item.PneumaticArmorItem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramprogression.visibility.VisibilityShape.Kind.VENT;
import static art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations.Perk;

final class CompressedVent {
    static final String UNLOCK = "Pump a full Manual Compressor cycle yourself.";
    private static final Map<ServerPlayer, VentJet> BRACES = new WeakHashMap<>();

    private record Supply(IAirHandlerItem tank, int extraTicks) {}

    private CompressedVent() {}

    static void install() {
        VisibilityFields.ventAccess(CompressedVent::rank);
        AdaptActions.register(Perk.VENT.id.toString(), CompressedVent::offer, CompressedVent::activate);
        MinecraftForge.EVENT_BUS.addListener(CompressedVent::renew);
        MinecraftForge.EVENT_BUS.addListener(CompressedVent::sweep);
    }

    static void stats(int level, StatLines lines) {
        lines.addLore("Unlock: " + UNLOCK);
        lines.addLore("Hold an air canister or wear pneumatic armor. Tap Adapt action.");
        lines.addLore("Cost: 50 mL of air. Fire again when the jet ends.");
        lines.addLore("I: Cut an 8-block lane through smoke and sand for 1 second.");
        if (level >= 2) lines.addLore("II: Sweep loose items and incoming arrows aside.");
        if (level >= 3) lines.addLore("III: Stand still and hold to keep the lane open. After 1 second, spend 10 mL every 0.2 seconds.");
    }

    private static int rank(ServerPlayer player) {
        return Perk.VENT.rank(player);
    }

    private static Supply supply(ServerPlayer player) {
        IAirHandlerItem best = null;
        int ticks = 0;
        for (var slot : EquipmentSlot.values()) {
            var stack = player.getItemBySlot(slot);
            if (stack.getCount() != 1) continue;
            if (slot.getType() == EquipmentSlot.Type.HAND ? !(stack.getItem() instanceof AbstractAirCanisterItem)
                    : !(stack.getItem() instanceof PneumaticArmorItem)) continue;
            var current = stack.getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).orElse(null);
            if (current == null) continue;
            if (best == null || current.getAir() > best.getAir()) best = current;
            ticks += VentJet.remainingTicks(current.getAir());
        }
        return new Supply(best, ticks);
    }

    private static AdaptActions.Offer offer(ServerPlayer player) {
        var supply = supply(player);
        if (supply.tank == null) return null;
        int rank = rank(player);
        if (rank <= 0) return null;
        var lane = VisibilityFields.owned(player, VENT);
        if (lane != null) {
            long ticks = lane.expires() - player.level().getGameTime();
            if (rank == 3 && BRACES.containsKey(player)) ticks += supply.extraTicks;
            long tenths = (ticks + 1) / 2;
            return new AdaptActions.Offer("Compressed Vent · " + tenths / 10 + "." + tenths % 10 + "s left", false);
        }
        return new AdaptActions.Offer("Compressed Vent · 50 mL · 1s" + (rank == 3 ? " · hold: 50 mL/s" : ""), supply.tank.getAir() >= VentJet.TAP);
    }

    private static boolean activate(ServerPlayer player, AdaptActions.Phase phase) {
        if (phase == AdaptActions.Phase.START) return fire(player);
        var brace = BRACES.get(player);
        if (brace == null) return false;
        long now = player.level().getGameTime();
        if (phase == AdaptActions.Phase.STOP) {
            BRACES.remove(player);
            if (brace.braced(now)) VisibilityFields.stop(player, VENT);
            return false;
        }
        return brace.step(now, player.getEyePosition(), rank(player)) == VentJet.Step.PREPAID
                && VisibilityFields.owned(player, VENT) == brace.lane() && supply(player).tank != null;
    }

    private static void renew(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.level instanceof ServerLevel level) || BRACES.isEmpty()) return;
        long nextTick = level.getGameTime() + 1;
        for (var player : level.players()) {
            var brace = BRACES.get(player);
            if (brace == null || nextTick < brace.lane().expires()) continue;
            if (!extend(player, brace, nextTick)) {
                BRACES.remove(player);
                VisibilityFields.stop(player, VENT);
            }
        }
    }

    private static boolean extend(ServerPlayer player, VentJet brace, long now) {
        var lane = brace.lane();
        if (brace.step(now, player.getEyePosition(), rank(player)) != VentJet.Step.RENEW
                || VisibilityFields.owned(player, VENT) != lane || player.isSleeping() || player.containerMenu != player.inventoryMenu) return false;
        if (!permitted(player, lane.start(), lane.end())) return false;
        Vec3 end = VisibilityFields.clippedEnd(player, lane.start(), lane.end());
        if (end == null || end.distanceToSqr(lane.end()) > 0.0001) return false;
        var next = VisibilityShape.vent(player.getUUID(), lane.start(), end, 3, now + VentJet.PULSE_TICKS);
        if (!publish(player, next, VentJet.PULSE)) return false;
        BRACES.put(player, new VentJet(next, brace.started()));
        if ((now - brace.started()) % 20 == 0) hiss(player);
        return true;
    }

    private static boolean fire(ServerPlayer player) {
        int rank = rank(player);
        if (rank <= 0 || VisibilityFields.owned(player, VENT) != null) return false;
        var start = player.getEyePosition();
        var end = VisibilityFields.clippedEnd(player, start, start.add(player.getLookAngle().scale(VisibilityShape.VENT_RANGE)));
        long now = player.level().getGameTime();
        if (end == null || !permitted(player, start, end)) {
            player.displayClientMessage(Component.literal("Aim into open, unprotected space."), true);
            return false;
        }
        var lane = VisibilityShape.vent(player.getUUID(), start, end, rank, now + VentJet.TAP_TICKS);
        if (!publish(player, lane, VentJet.TAP)) {
            player.displayClientMessage(Component.literal("No jet here. Check your air or try another spot."), true);
            return false;
        }
        hiss(player);
        if (rank < 3) return false;
        BRACES.put(player, new VentJet(lane, now));
        return true;
    }

    private static boolean publish(ServerPlayer player, VisibilityShape lane, int cost) {
        var tank = supply(player).tank;
        return tank != null && VisibilityFields.publish(player, lane, () -> VentJet.debit(cost, tank::getAir, tank::addAir));
    }

    private static boolean permitted(ServerPlayer player, Vec3 start, Vec3 end) {
        int steps = (int) Math.ceil(start.distanceTo(end) * 2);
        for (int index = 1; index <= steps; index++) {
            if (!VisibilityAccess.permits(player, Perk.VENT.id, start.lerp(end, (double) index / steps))) return false;
        }
        return true;
    }

    private static void hiss(ServerPlayer player) {
        player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.85F, 1.6F);
    }

    private static void sweep(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var lane = VisibilityFields.owned(player, VENT);
        if (lane == null || lane.rank() < 2 || rank(player) < lane.rank()) return;
        var targets = new ArrayList<Entity>();
        var box = new AABB(lane.start(), lane.end()).inflate(lane.radius() + 4);
        player.serverLevel().getEntities(EntityTypeTest.forClass(Entity.class), box,
                entity -> entity instanceof ItemEntity || entity instanceof AbstractArrow, targets, 64);
        for (var entity : targets) {
            if (entity instanceof AbstractArrow arrow && arrow.getOwner() == player) continue;
            var point = entity.position();
            var motion = VentJet.sweep(lane, point, entity.getDeltaMovement(), entity instanceof AbstractArrow);
            if (motion == null || entity instanceof ItemEntity item && !VisibilityAccess.mayMove(player, item)
                    || !VisibilityAccess.permits(player, Perk.VENT.id, point)
                    || !VisibilityAccess.permits(player, Perk.VENT.id, point.add(motion))) continue;
            var reached = VisibilityFields.clippedEnd(player, lane.start(), point);
            if (reached == null || reached.distanceToSqr(point) > 0.0001) continue;
            entity.setDeltaMovement(motion);
            entity.hurtMarked = true;
        }
    }
}
