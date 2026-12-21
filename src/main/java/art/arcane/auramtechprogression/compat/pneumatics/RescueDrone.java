package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.VisibilityAccess;
import art.arcane.auramprogression.visibility.VisibilityFields;
import me.desht.pneumaticcraft.api.PNCCapabilities;
import me.desht.pneumaticcraft.common.entity.drone.DroneEntity;
import me.desht.pneumaticcraft.common.item.GPSToolItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations.Perk.DRONE;

public final class RescueDrone {
    private record Mission(UUID owner, Vec3 pin, int slot, ItemStack cargo, long expires, UUID pilot, Vec3 ledge) {
        boolean tow() { return slot < 0; }
    }

    private static final Map<DroneEntity, Mission> FLIGHTS = new WeakHashMap<>();

    private RescueDrone() {}

    static void install() {
        AdaptActions.register(DRONE.id.toString(), RescueDrone::offer, RescueDrone::dispatch);
        MinecraftForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getEntity() instanceof DroneEntity drone && !event.getLevel().isClientSide()) FLIGHTS.remove(drone);
        });
    }

    private static Vec3 pin(ServerPlayer player) {
        var stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GPSToolItem)) return null;
        var pos = GPSToolItem.getGPSLocation(player.getUUID(), stack.copy()).orElse(null);
        if (pos == null || player.distanceToSqr(pos.getCenter()) > 1024 || !player.level().hasChunkAt(pos)
                || !player.level().getWorldBorder().isWithinBounds(pos) || !VisibilityAccess.permits(player, DRONE.id, pos.getCenter())) return null;
        var destination = pos.above().getCenter();
        if (player.level().isOutsideBuildHeight(pos.above()) || !VisibilityAccess.permits(player, DRONE.id, destination)
                || !player.level().noCollision(new AABB(destination, destination).inflate(.2))) return null;
        return destination;
    }

    private static AdaptActions.Offer offer(ServerPlayer player) {
        if (!(player.getMainHandItem().getItem() instanceof GPSToolItem) || !(BuddyHose.aimed(player) instanceof DroneEntity drone)
                || !player.getUUID().equals(drone.getOwnerUUID())) return null;
        int rank = DRONE.rank(player);
        if (rank == 0) return null;
        if (FLIGHTS.containsKey(drone)) return new AdaptActions.Offer("Rescue Drone · cancel flight", true);
        var tank = BuddyHose.cartridge(player.getOffhandItem());
        boolean tow = rank == 3 && player.getOffhandItem().is(Items.LEAD);
        String label = tow ? "tow" : rank > 1 ? "deliver or dock" : "deliver";
        return new AdaptActions.Offer("Rescue Drone · " + label + " · 40 mL/s + flight", pin(player) != null
                && (tow || tank != null && tank.getAir() > 0) && !drone.isAIOverridden() && drone.getDronePressure() > .01F);
    }

    static boolean dispatch(ServerPlayer player, AdaptActions.Phase phase) {
        if (phase != AdaptActions.Phase.START) return false;
        var offer = offer(player);
        if (offer == null || !offer.ready() || !(BuddyHose.aimed(player) instanceof DroneEntity drone)) return false;
        if (FLIGHTS.remove(drone) != null) {
            drone.getNavigation().stop();
            return false;
        }
        Vec3 pin = pin(player);
        if (pin == null || !VisibilityFields.loaded(player.serverLevel(), new AABB(drone.position(), pin).inflate(1))
                || !VisibilityAccess.permits(player, DRONE.id, drone.position())) return false;
        int slot = -1;
        var cargo = ItemStack.EMPTY;
        if (!player.getOffhandItem().is(Items.LEAD)) {
            var inv = drone.getInv();
            var stack = player.getOffhandItem();
            for (int index = 0; index < inv.getSlots(); index++) {
                if (!inv.getStackInSlot(index).isEmpty() || !inv.insertItem(index, stack.copy(), true).isEmpty()) continue;
                if (!inv.insertItem(index, stack.copy(), false).isEmpty()) return false;
                stack.shrink(1);
                cargo = inv.getStackInSlot(index);
                slot = index;
                break;
            }
            if (slot == -1) {
                player.displayClientMessage(Component.literal("Make room in your drone first."), true);
                return false;
            }
        }
        FLIGHTS.put(drone, new Mission(player.getUUID(), pin, slot, cargo, player.level().getGameTime() + 400, null, null));
        return false;
    }

    public static void tick(DroneEntity drone, boolean hacked) {
        if (!(drone.level() instanceof ServerLevel level)) return;
        var mission = FLIGHTS.get(drone);
        if (mission == null) return;
        if (!hacked && !drone.isAIOverridden() && mission.expires > level.getGameTime()
                && drone.getOwner() instanceof ServerPlayer owner && owner.level() == level && owner.getUUID().equals(mission.owner)
                && fly(level, drone, owner, mission)) return;
        FLIGHTS.remove(drone);
        drone.getNavigation().stop();
    }

    private static boolean fly(ServerLevel level, DroneEntity drone, ServerPlayer owner, Mission mission) {
        int rank = DRONE.rank(owner);
        var fuel = drone.getCapability(PNCCapabilities.AIR_HANDLER_CAPABILITY).orElse(null);
        if (rank < (mission.tow() ? 3 : 1) || fuel == null || fuel.getPressure() <= .01F || fuel.getAir() < 2
                || !VisibilityFields.loaded(level, new AABB(drone.position(), mission.pin).inflate(1))
                || !VisibilityAccess.permits(owner, DRONE.id, mission.pin) || !VisibilityAccess.permits(owner, DRONE.id, drone.position())
                || !mission.tow() && (mission.slot >= drone.getInv().getSlots() || drone.getInv().getStackInSlot(mission.slot) != mission.cargo)) return false;
        fuel.addAir(-2);
        if (mission.pilot != null) return tow(level, owner, drone, mission);
        if (drone.position().distanceToSqr(mission.pin) > 4) {
            if (drone.tickCount % 5 == 0) drone.getPathNavigator().moveToXYZ(mission.pin.x, mission.pin.y, mission.pin.z);
            return true;
        }
        ServerPlayer pilot = rank < 2 ? null : level.players().stream().filter(candidate -> BuddyHose.willing(candidate)
                && candidate.distanceToSqr(mission.pin) <= 16 && drone.hasLineOfSight(candidate)
                && VisibilityAccess.permits(owner, DRONE.id, candidate.position())
                && (mission.tow() ? falling(candidate) && FLIGHTS.values().stream().noneMatch(flight -> candidate.getUUID().equals(flight.pilot))
                                   : BuddyHose.suit(candidate) != null))
                .min(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(mission.pin))).orElse(null);
        if (mission.tow()) {
            if (pilot == null) return true;
            var ledge = ledge(owner, pilot);
            if (ledge == null) return true;
            var attached = new Mission(owner.getUUID(), mission.pin, -1, ItemStack.EMPTY, mission.expires, pilot.getUUID(), ledge);
            FLIGHTS.put(drone, attached);
            return tow(level, owner, drone, attached);
        }
        if (!level.noCollision(new AABB(mission.pin, mission.pin).inflate(.2))) return false;
        var end = VisibilityFields.clippedEnd(owner, drone.getEyePosition(), mission.pin);
        if (end == null ? drone.getEyePosition().distanceToSqr(mission.pin) >= .01 : end.distanceToSqr(mission.pin) > .01) return false;
        var inv = drone.getInv();
        var cargo = inv.extractItem(mission.slot, 1, false);
        if (cargo.isEmpty()) return false;
        if (pilot != null) {
            var source = BuddyHose.cartridge(cargo);
            for (int part = 0; part < 4; part++) {
                if (BuddyHose.transfer(source, BuddyHose.suit(pilot), Integer.MAX_VALUE, 0) == 0) break;
            }
        }
        var drop = new ItemEntity(level, mission.pin.x, mission.pin.y, mission.pin.z, cargo);
        drop.setDeltaMovement(Vec3.ZERO);
        if (!level.addFreshEntity(drop)) inv.setStackInSlot(mission.slot, cargo);
        return false;
    }

    static boolean falling(ServerPlayer pilot) {
        return !pilot.onGround() && !pilot.isFallFlying() && !pilot.isInWater()
                && (pilot.fallDistance > 0 || pilot.getDeltaMovement().y < -.08);
    }

    private static Vec3 ledge(ServerPlayer owner, ServerPlayer pilot) {
        var level = owner.serverLevel();
        Vec3 best = null;
        double nearest = 37;
        for (var pos : BlockPos.betweenClosed(pilot.blockPosition().offset(-5, -3, -5), pilot.blockPosition().offset(5, 2, 5))) {
            Vec3 destination = Vec3.atBottomCenterOf(pos.above());
            double distance = pilot.distanceToSqr(destination);
            if (distance >= nearest || !level.hasChunkAt(pos) || !level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP)
                    || !level.getFluidState(pos.above()).isEmpty() || !safePath(owner, pilot, destination)) continue;
            best = destination;
            nearest = distance;
        }
        return best;
    }

    private static boolean safePath(ServerPlayer owner, ServerPlayer pilot, Vec3 end) {
        var level = owner.serverLevel();
        Vec3 start = pilot.position();
        if (!VisibilityFields.loaded(level, new AABB(start, end).inflate(1))) return false;
        var peak = new Vec3(start.x, Math.max(end.y, start.y), start.z);
        for (int index = 0; index <= 24; index++) {
            var point = index < 8 ? start.lerp(peak, index / 8.0) : peak.lerp(end, (index - 8) / 16.0);
            if (!level.getWorldBorder().isWithinBounds(BlockPos.containing(point)) || !VisibilityAccess.permits(owner, DRONE.id, point)
                    || !level.noCollision(pilot, pilot.getBoundingBox().move(point.subtract(start)))) return false;
        }
        return true;
    }

    private static boolean tow(ServerLevel level, ServerPlayer owner, DroneEntity drone, Mission mission) {
        if (!(level.getPlayerByUUID(mission.pilot) instanceof ServerPlayer pilot) || !BuddyHose.willing(pilot)
                || pilot.distanceToSqr(drone) > 100 || !drone.hasLineOfSight(pilot) || !safePath(owner, pilot, mission.ledge)
                || !level.getBlockState(BlockPos.containing(mission.ledge).below()).isFaceSturdy(level, BlockPos.containing(mission.ledge).below(), Direction.UP)) return false;
        var delta = mission.ledge.subtract(pilot.position());
        pilot.fallDistance = 0;
        if (delta.lengthSqr() < .16) {
            pilot.setDeltaMovement(Vec3.ZERO);
            pilot.hurtMarked = true;
            return false;
        }
        pilot.setDeltaMovement(delta.y > .1 ? new Vec3(0, Math.min(.6, delta.y + .08), 0) : delta.normalize().scale(.45).add(0, .08, 0));
        pilot.hurtMarked = true;
        level.sendParticles(ParticleTypes.CLOUD, pilot.getX(), pilot.getY(), pilot.getZ(), 4, .2, .1, .2, .02);
        return true;
    }
}
