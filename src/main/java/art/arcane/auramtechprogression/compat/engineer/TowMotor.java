package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class TowMotor {
    private static final Map<ServerPlayer, TowMotor> motors = new HashMap<>();
    private final ServerLevel level;
    private final BlockPos anchor;
    private final boolean lift;
    private final List<AbstractMinecart> train = new ArrayList<>();
    private Vec3 direction;
    private long deadline;

    private TowMotor(ServerPlayer player, BlockPos pos, boolean lift) {
        level = player.serverLevel();
        anchor = pos;
        this.lift = lift;
    }

    static boolean anchor(ServerPlayer player, BlockPos pos) {
        int rank = FieldKit.rank(player, Perk.DIESEL, pos);
        var state = player.level().getBlockState(pos);
        boolean lift = !(state.getBlock() instanceof BaseRailBlock);
        if (rank == 0 || lift && (rank < 3 || !state.isFaceSturdy(player.level(), pos, Direction.UP))) return false;
        motors.put(player, new TowMotor(player, pos, lift));
        return FieldKit.say(player, "Winch set. Sneak and use a lead on a freight cart within 32 blocks.");
    }

    static void hook(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !player.isSecondaryUseActive()
                || event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().is(Items.LEAD)
                || !(event.getTarget() instanceof AbstractMinecart cart) || !player.canReach(cart, 0)) return;
        var motor = motors.get(player);
        if (motor == null || motor.level != player.level() || !motor.train.isEmpty()) return;
        var start = cart.blockPosition();
        int rank = FieldKit.rank(player, Perk.DIESEL, motor.anchor);
        if (rank < (motor.lift ? 3 : 1) || !start.closerThan(motor.anchor, 33) || !motor.allowed(player, cart)) return;
        int east = motor.anchor.getX() - start.getX();
        int south = motor.anchor.getZ() - start.getZ();
        if (motor.lift ? Math.abs(east) + Math.abs(south) != 1 || start.getY() >= motor.anchor.getY()
                : (east == 0) == (south == 0) || !motor.rail(player, start)) {
            FieldKit.say(player, "Use a straight track or a shaft beside the platform.");
            return;
        }
        var fuel = player.getInventory().items.stream().filter(stack -> FieldKit.is(stack, "biodiesel_bucket")).findFirst().orElse(player.getOffhandItem());
        if (!FieldKit.is(fuel, "biodiesel_bucket")) {
            FieldKit.say(player, "Bring one bucket of biodiesel.");
            return;
        }
        motor.direction = new Vec3(east, 0, south).normalize();
        motor.train.add(cart);
        if (rank >= 2 && !motor.lift) {
            for (int index = 1; index < 5; index++) {
                var behind = cart.position().subtract(motor.direction.scale(index * 1.15));
                var next = motor.level.getEntitiesOfClass(AbstractMinecart.class, AABB.ofSize(behind, .7, 1.5, .7),
                        other -> !motor.train.contains(other) && motor.allowed(player, other) && motor.rail(player, other.blockPosition()));
                if (next.size() != 1) break;
                motor.train.add(next.get(0));
            }
        }
        fuel.shrink(1);
        player.getInventory().placeItemBackInInventory(new ItemStack(Items.BUCKET));
        motor.deadline = motor.level.getGameTime() + 240;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        FieldKit.say(player, "Hauling " + motor.train.size() + (motor.lift ? " load up the shaft." : " along the rails."));
    }

    private boolean allowed(ServerPlayer player, AbstractMinecart cart) {
        return cart.isAlive() && cart.level() == level && !cart.isVehicle() && !cart.isPassenger()
                && EngineerAdaptations.access(player, Perk.DIESEL, cart.blockPosition());
    }

    private boolean rail(ServerPlayer player, BlockPos pos) {
        return EngineerAdaptations.access(player, Perk.DIESEL, pos) && (level.getBlockState(pos).getBlock() instanceof BaseRailBlock
                || level.getBlockState(pos.below()).getBlock() instanceof BaseRailBlock);
    }

    static void tick(ServerPlayer player) {
        var motor = motors.get(player);
        if (motor == null || motor.train.isEmpty()) return;
        if (motor.level != player.level() || motor.level.getGameTime() >= motor.deadline
                || FieldKit.rank(player, Perk.DIESEL, motor.anchor) < (motor.lift ? 3 : motor.train.size() > 1 ? 2 : 1)
                || motor.train.stream().anyMatch(cart -> !motor.allowed(player, cart)) || !motor.pull(player)) {
            motor.train.forEach(cart -> cart.setDeltaMovement(Vec3.ZERO));
            clear(player);
        }
    }

    private boolean pull(ServerPlayer player) {
        var lead = train.get(0);
        if (lift) {
            if (!level.getBlockState(anchor).isFaceSturdy(level, anchor, Direction.UP)) return false;
            var top = Vec3.atBottomCenterOf(anchor.above());
            var motion = lead.getY() < top.y ? new Vec3(0, Math.min(.25, top.y - lead.getY()), 0) : top.subtract(lead.position());
            if (motion.length() < .03) return false;
            if (motion.length() > .25) motion = motion.normalize().scale(.25);
            if (!EngineerAdaptations.access(player, Perk.DIESEL, BlockPos.containing(lead.position().add(motion)))
                    || !level.noCollision(lead, lead.getBoundingBox().move(motion))) return false;
            lead.setDeltaMovement(0, .04, 0);
            lead.teleportTo(lead.getX() + motion.x, lead.getY() + motion.y, lead.getZ() + motion.z);
            return true;
        }
        if (!rail(player, anchor) || Vec3.atCenterOf(anchor).subtract(lead.position()).dot(direction) <= .2) return false;
        for (var cart : train) {
            var next = BlockPos.containing(cart.position().add(direction.scale(.4)));
            if (!rail(player, cart.blockPosition()) || !rail(player, next) && !rail(player, next.above())) return false;
            cart.setDeltaMovement(direction.scale(.32));
        }
        return true;
    }

    static void clear(ServerPlayer player) {
        motors.remove(player);
    }
}
