package art.arcane.auramtechprogression.compat.thermal;

import art.arcane.auramtechprogression.compat.field.FieldActions.Action;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.*;

import static art.arcane.auramtechprogression.compat.field.FieldActions.*;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.*;
import static art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations.Perk.*;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.*;

public final class RailService {
    public interface Air { boolean auram$breathe(); }
    private record Strip(BlockPos start, Direction facing, BlockPos stop) {}
    private record Diver(AbstractMinecart cart, UUID host) {}
    private static final Map<ServerPlayer, Diver> DIVERS = new WeakHashMap<>();
    private AbstractMinecart tank;
    private BlockPos home;
    private boolean returning;
    private final List<Strip> strips = new ArrayList<>();
    private final Set<Strip> passed = new HashSet<>();

    static void install() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> DIVERS.remove(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> DIVERS.remove(event.getEntity()));
        bus.addListener((PlayerEvent.Clone event) -> DIVERS.remove(event.getOriginal()));
    }

    private static boolean parked(AbstractMinecart cart) {
        return cart.isAlive() && cart.getDeltaMovement().horizontalDistanceSqr() < 0.0001 && !cart.isVehicle();
    }

    static void launch(ServerPlayer player, AbstractMinecart cart) {
        var stack = player.getOffhandItem();
        var pos = cart.blockPosition();
        if (!parked(cart) || cart.level() != player.level() || !HeatReservoir.accepts(stack) || HeatReservoir.stored(stack) < 20
                || !permits(player, HEAT, 3, pos, true)) return;
        var level = player.level();
        if (!level.getBlockState(pos).is(BlockTags.RAILS)) pos = pos.below();
        if (!permits(player, HEAT, 3, pos, true)) return;
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BaseRailBlock track)) return;
        var direction = switch (track.getRailDirection(state, level, pos, cart)) {
            case ASCENDING_NORTH -> Direction.NORTH;
            case ASCENDING_SOUTH -> Direction.SOUTH;
            case ASCENDING_WEST -> Direction.WEST;
            case ASCENDING_EAST -> Direction.EAST;
            case NORTH_SOUTH -> player.getDirection().getAxis() == Direction.Axis.Z ? player.getDirection() : Direction.NORTH;
            case EAST_WEST -> player.getDirection().getAxis() == Direction.Axis.X ? player.getDirection() : Direction.EAST;
            default -> null;
        };
        if (direction == null || !permits(player, HEAT, 3, pos.relative(direction), true)) return;
        var fluid = cart.getCapability(ForgeCapabilities.FLUID_HANDLER).resolve().orElse(null);
        if (!(cart instanceof Container cargo && !cargo.isEmpty() && cargo.stillValid(player))
                && (fluid == null || fluid.getTanks() == 0 || fluid.getFluidInTank(0).isEmpty())) return;
        HeatReservoir.set(stack, 0);
        cart.setDeltaMovement(Vec3.atLowerCornerOf(direction.getNormal()).scale(.55));
        cart.hurtMarked = true;
        player.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, cart.getX(), cart.getY(), cart.getZ(), 25, .3, .3, .3, .1);
    }

    void bind(ServerPlayer player, AbstractMinecart cart) {
        if (!parked(cart) || cart.level() != player.level() || !BuiltInRegistries.ENTITY_TYPE.getKey(cart.getType()).equals(ThermodynamicsProgress.id("fluid_minecart"))
                || !permits(player, WATER, 1, cart.blockPosition(), true)) return;
        tank = cart;
        home = cart.blockPosition();
        strips.clear();
        passed.clear();
        returning = false;
        tell(player, "Tank selected. Face along the row and press Adapt at farmland near a rail (4 blocks across, 2 up or down).");
    }

    void strip(ServerPlayer player, BlockPos pos) {
        if (tank == null || !permits(player, WATER, 1, pos, true) || !(player.level().getBlockState(pos).getBlock() instanceof FarmBlock)) return;
        var stop = BlockPos.findClosestMatch(pos, 4, 2, rail -> permitted(player, rail, false) && player.level().getBlockState(rail).is(BlockTags.RAILS));
        if (stop.isEmpty()) { tell(player, "No rail nearby."); return; }
        if (!strips.isEmpty() && (rank(player, WATER) < 2 || strips.size() == 4)) passed.remove(strips.remove(0));
        strips.add(new Strip(pos, player.getDirection(), stop.get().immutable()));
        tell(player, "Strip " + strips.size() + ": send the cart past " + stop.get().toShortString());
    }

    private void irrigate(ServerPlayer player) {
        if (tank == null) return;
        if (!tank.isAlive() || tank.level() != player.level() || !permits(player, WATER, 1, tank.blockPosition(), true)) { tank = null; return; }
        var water = tank.getCapability(ForgeCapabilities.FLUID_HANDLER).resolve().orElse(null);
        if (water == null) return;
        int rank = rank(player, WATER);
        if (rank >= 3 && (returning || water.drain(new FluidStack(Fluids.WATER, 800), SIMULATE).getAmount() < 800)) {
            refill(player, water);
            return;
        }
        for (int index = 0; index < Math.min(strips.size(), rank == 1 ? 1 : 4); index++) {
            var strip = strips.get(index);
            if (!strip.stop.closerToCenterThan(tank.position(), 1.4)) { passed.remove(strip); continue; }
            if (parked(tank) || !passed.add(strip)) continue;
            for (int step = 0; step < 8; step++) {
                var pos = strip.start.relative(strip.facing, step);
                if (!permits(player, WATER, index == 0 ? 1 : 2, pos, true)) break;
                var soil = player.level().getBlockState(pos);
                if (!(soil.getBlock() instanceof FarmBlock) || !(player.level().getBlockState(pos.above()).getBlock() instanceof CropBlock)) continue;
                if (rank >= 3 && soil.getValue(FarmBlock.MOISTURE) == 7) continue;
                var cost = new FluidStack(Fluids.WATER, 100);
                if (water.drain(cost, SIMULATE).getAmount() != 100) break;
                var paid = water.drain(cost, EXECUTE);
                if (paid.getAmount() != 100 || soil.getValue(FarmBlock.MOISTURE) < 7
                        && !player.level().setBlockAndUpdate(pos, soil.setValue(FarmBlock.MOISTURE, 7))) water.fill(paid, EXECUTE);
            }
        }
    }

    private void refill(ServerPlayer player, IFluidHandler water) {
        var current = tank.blockPosition();
        if (!permits(player, WATER, 3, home, true) || current.getY() != home.getY() || tank.isVehicle()) return;
        if (!current.equals(home)) {
            var delta = home.subtract(current);
            if (delta.getX() != 0 && delta.getZ() != 0 || current.distManhattan(home) > 32) return;
            var direction = Direction.getNearest(delta.getX(), 0, delta.getZ());
            for (int step = 0; step <= current.distManhattan(home); step++) {
                var pos = current.relative(direction, step);
                if (!permits(player, WATER, 3, pos, true)) return;
                var rail = player.level().getBlockState(pos);
                var shape = direction.getAxis() == Direction.Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
                if (!(rail.getBlock() instanceof BaseRailBlock track) || track.getRailDirection(rail, player.level(), pos, tank) != shape
                        || !player.level().noCollision(tank, tank.getBoundingBox().move(pos.subtract(current)))) return;
            }
            tank.setDeltaMovement(Vec3.atLowerCornerOf(direction.getNormal()).scale(.3));
            returning = true;
            return;
        }
        tank.setDeltaMovement(Vec3.ZERO);
        for (var side : Direction.values()) {
            var pos = home.relative(side);
            if (!permits(player, WATER, 3, pos, true)) continue;
            var source = player.level().getBlockEntity(pos);
            if (source == null) continue;
            var fluid = source.getCapability(ForgeCapabilities.FLUID_HANDLER, side.getOpposite()).resolve().orElse(null);
            if (fluid != null && !FluidUtil.tryFluidTransfer(water, fluid, new FluidStack(Fluids.WATER, 8000), true).isEmpty()) {
                returning = false;
                tell(player, "Rain Rail refilled.");
                return;
            }
        }
    }

    Action hose(ServerPlayer player) {
        if (DIVERS.containsKey(player)) return player.isShiftKeyDown()
                ? new Action("Air Line: reel in", () -> reel(player)) : new Action("Disconnect hose", () -> DIVERS.remove(player));
        if (!(entity(player) instanceof AbstractMinecart cart) || !(cart instanceof Air)) return null;
        return new Action("Air Line: attach lead", () -> connect(player, cart));
    }

    static void connect(ServerPlayer player, AbstractMinecart cart) {
        if (!(cart instanceof Air) || !parked(cart) || cart.level() != player.level() || !player.getMainHandItem().is(Items.LEAD)
                || !permitted(player, cart.blockPosition(), true) || player.isPassenger()) return;
        DIVERS.entrySet().removeIf(entry -> !valid(entry.getKey(), entry.getValue()));
        var other = DIVERS.entrySet().stream().filter(entry -> entry.getValue().cart == cart).toList();
        if (other.size() >= 2) return;
        var host = other.isEmpty() ? player : other.get(0).getKey();
        if (!permits(host, AIR, host == player ? 1 : 3, cart.blockPosition(), true)) return;
        DIVERS.put(player, new Diver(cart, host.getUUID()));
        tell(player, "Hose attached. Keep holding the lead within 16 blocks.");
    }

    private static boolean valid(ServerPlayer player, Diver diver) {
        var cart = diver.cart;
        var host = player.server.getPlayerList().getPlayer(diver.host);
        return host != null && host.level() == player.level() && cart.level() == player.level() && parked(cart)
                && player.isAlive() && !player.isPassenger() && player.getMainHandItem().is(Items.LEAD) && player.distanceToSqr(cart) <= 256
                && DIVERS.get(host) != null && DIVERS.get(host).cart == cart && permitted(player, cart.blockPosition(), true)
                && permits(host, AIR, player == host ? 1 : 3, cart.blockPosition(), true);
    }

    static void reel(ServerPlayer player) {
        var diver = DIVERS.get(player);
        if (diver == null || !diver.host.equals(player.getUUID()) || !valid(player, diver) || rank(player, AIR) < 2) return;
        var cart = diver.cart;
        var group = DIVERS.entrySet().stream().filter(entry -> entry.getValue().cart == cart && valid(entry.getKey(), entry.getValue())).toList();
        var moves = new HashMap<ServerPlayer, Vec3>();
        for (var entry : group) {
            var actor = entry.getKey();
            var end = cart.position().add(actor == player ? 1.1 : -1.1, 0, 0);
            var delta = end.subtract(actor.position());
            int steps = (int)Math.ceil(delta.length() * 3);
            for (int step = 1; step <= steps; step++) {
                var shift = delta.scale((double)step / steps);
                var pos = BlockPos.containing(actor.position().add(shift));
                if (!permitted(actor, pos, false) || !permits(player, AIR, group.size() > 1 ? 3 : 2, pos, false)
                        || !actor.level().noCollision(actor, actor.getBoundingBox().move(shift))) return;
            }
            moves.put(actor, end);
        }
        moves.forEach((actor, end) -> {
            actor.teleportTo(end.x, end.y, end.z);
            actor.setDeltaMovement(Vec3.ZERO);
            DIVERS.remove(actor);
        });
    }

    void tick(ServerPlayer player) {
        irrigate(player);
        var diver = DIVERS.get(player);
        if (diver == null) return;
        if (!valid(player, diver)) { DIVERS.remove(player); return; }
        if (player.isUnderWater() && player.getAirSupply() < player.getMaxAirSupply() && ((Air) diver.cart).auram$breathe())
            player.setAirSupply(player.getAirSupply() + 1);
    }
}
