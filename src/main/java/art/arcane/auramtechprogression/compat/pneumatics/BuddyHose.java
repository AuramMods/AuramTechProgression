package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.VisibilityAccess;
import art.arcane.auramprogression.visibility.VisibilityFields;
import me.desht.pneumaticcraft.api.PNCCapabilities;
import me.desht.pneumaticcraft.api.tileentity.IAirHandler;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import me.desht.pneumaticcraft.common.item.AbstractAirCanisterItem;
import me.desht.pneumaticcraft.common.item.PneumaticArmorItem;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations.Perk.COUPLER;

final class BuddyHose {
    private static final String RESERVE = "auram.hoseReserve";
    private record Clip(UUID target, long start) {}
    private static final Map<ServerPlayer, Clip> CLIPS = new WeakHashMap<>();

    private BuddyHose() {}

    static void install() {
        AdaptActions.register(COUPLER.id.toString(), BuddyHose::offer, BuddyHose::use);
        MinecraftForge.EVENT_BUS.addListener(BuddyHose::tick);
        MinecraftForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) CLIPS.remove(player);
        });
    }

    static IAirHandler tank(ItemStack stack) {
        return stack.getCount() != 1 ? null : stack.getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).orElse(null);
    }

    static IAirHandler cartridge(ItemStack stack) {
        return stack.getItem() instanceof AbstractAirCanisterItem ? tank(stack) : null;
    }

    static IAirHandler suit(ServerPlayer player) {
        IAirHandler best = null;
        for (var slot : EquipmentSlot.values()) {
            var stack = player.getItemBySlot(slot);
            if (slot.getType() != EquipmentSlot.Type.ARMOR || !(stack.getItem() instanceof PneumaticArmorItem)) continue;
            var part = tank(stack);
            if (part != null && room(part) > 0 && (best == null || part.getAir() * (long) best.getVolume() < best.getAir() * (long) part.getVolume())) best = part;
        }
        return best;
    }

    static boolean willing(ServerPlayer target) {
        return target.isAlive() && !target.isSpectator() && !target.isPassenger() && target.isHolding(Items.FEATHER);
    }

    static Entity aimed(ServerPlayer player) {
        var start = player.getEyePosition();
        var end = VisibilityFields.clippedEnd(player, start, start.add(player.getLookAngle().scale(8)));
        if (end == null) return null;
        var hit = ProjectileUtil.getEntityHitResult(player, start, end, new AABB(start, end).inflate(.5),
                entity -> entity instanceof ServerPlayer || entity instanceof DroneEntity, 64);
        return hit == null ? null : hit.getEntity();
    }

    private static boolean allowed(ServerPlayer player, Entity target) {
        return target != null && target.isAlive() && target.level() == player.level() && target.distanceToSqr(player) <= 64
                && (target instanceof ServerPlayer pilot && willing(pilot) || target instanceof DroneEntity drone && player.getUUID().equals(drone.getOwnerUUID()))
                && player.hasLineOfSight(target) && VisibilityAccess.permits(player, COUPLER.id, target.position());
    }

    private static int room(IAirHandler tank) {
        return Math.max(0, (int) (tank.getVolume() * tank.maxPressure()) - tank.getAir());
    }

    static int transfer(IAirHandler source, IAirHandler destination, int limit, int reserve) {
        if (source == null || destination == null || source == destination) return 0;
        return AirFlow.transfer(flow(source), flow(destination), limit, reserve);
    }

    private static AirFlow.Tank flow(IAirHandler tank) {
        return new AirFlow.Tank(tank::getAir, tank::addAir, (int) (tank.getVolume() * tank.maxPressure()));
    }

    private static IAirHandler recipient(ServerPlayer player, Entity target, boolean automatic) {
        if (target instanceof DroneEntity drone) return drone.getCapability(PNCCapabilities.AIR_HANDLER_CAPABILITY).orElse(null);
        var pilot = (ServerPlayer) target;
        if (!automatic) {
            var tool = tank(pilot == player ? player.getOffhandItem() : pilot.getMainHandItem());
            if (tool != null) return tool;
        }
        return suit(pilot);
    }

    private static int nextReserve(ServerPlayer player) {
        return switch (player.getPersistentData().getInt(RESERVE)) {
            case 0 -> 500;
            case 500 -> 1000;
            default -> 0;
        };
    }

    private static AdaptActions.Offer offer(ServerPlayer player) {
        var source = cartridge(player.getMainHandItem());
        if (source == null) return null;
        int rank = COUPLER.rank(player);
        if (rank == 0) return null;
        if (rank == 3 && player.getOffhandItem().is(Items.REDSTONE_TORCH)) {
            return new AdaptActions.Offer("Buddy Hose · set reserve: " + nextReserve(player) + " mL", true);
        }
        if (CLIPS.containsKey(player)) return new AdaptActions.Offer("Buddy Hose · unclip", true);
        Entity target = aimed(player);
        if (target != null && (!allowed(player, target) || rank == 1 && (!(target instanceof ServerPlayer) || target.distanceToSqr(player) > 9))) return null;
        if (target != null && rank >= 2) return new AdaptActions.Offer("Buddy Hose · clip · 250 mL/s · 8 blocks", true);
        var destination = recipient(player, target == null ? player : target, false);
        if (destination == null) return null;
        int amount = Math.min(250, Math.min(room(destination), source.getAir()));
        return new AdaptActions.Offer("Buddy Hose · feed " + Math.max(0, amount) + " mL", amount > 0);
    }

    static boolean use(ServerPlayer player, AdaptActions.Phase phase) {
        if (phase != AdaptActions.Phase.START || offer(player) == null) return false;
        int rank = COUPLER.rank(player);
        if (rank == 3 && player.getOffhandItem().is(Items.REDSTONE_TORCH)) {
            int value = nextReserve(player);
            player.getPersistentData().putInt(RESERVE, value);
            player.displayClientMessage(Component.literal(value == 0 ? "Automatic reserve off" : "Keep " + value + " mL · refill low suits"), true);
            return false;
        }
        if (CLIPS.remove(player) != null) return false;
        Entity target = aimed(player);
        if (target != null && rank >= 2) CLIPS.put(player, new Clip(target.getUUID(), player.level().getGameTime()));
        feed(player, target == null ? player : target, rank);
        return false;
    }

    private static void feed(ServerPlayer player, Entity target, int rank) {
        int reserve = rank == 3 && target != player ? player.getPersistentData().getInt(RESERVE) : 0;
        var destination = recipient(player, target, reserve > 0);
        if (destination == null || reserve > 0 && target instanceof ServerPlayer && destination.getAir() >= destination.getVolume()) return;
        var source = cartridge(player.getMainHandItem());
        if (reserve > 0 && (source == null || source.getAir() <= reserve)) {
            for (var stack : player.getInventory().items) {
                source = cartridge(stack);
                if (source != null && source.getAir() > reserve) break;
            }
        }
        int moved = transfer(source, destination, 250, reserve);
        if (moved <= 0) return;
        player.displayClientMessage(Component.literal("Buddy Hose · sent " + moved + " mL"), true);
        player.serverLevel().sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + .75, target.getZ(), 5, .15, .15, .15, .01);
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || !CLIPS.containsKey(player)) return;
        var clip = CLIPS.get(player);
        Entity target = player.serverLevel().getEntity(clip.target);
        int rank = COUPLER.rank(player);
        if (rank < 2 || !allowed(player, target)) CLIPS.remove(player);
        else if (player.level().getGameTime() > clip.start && (player.level().getGameTime() - clip.start) % 20 == 0) feed(player, target, rank);
    }
}
