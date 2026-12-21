package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.equipment.armor.BacktankUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk.AIR;

public final class BacktankBrake {
    private static final ThreadLocal<ServerPlayer> VENTING = new ThreadLocal<>();

    private record Seat(AbstractContraptionEntity ride, int index, Vec3 motion) {}

    private BacktankBrake() {}

    public static boolean venting(ServerPlayer player) {
        return VENTING.get() == player;
    }

    static void use(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().is(Items.FEATHER)
                || !CreationistControls.wrench(event.getEntity())) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getCooldowns().isOnCooldown(Items.FEATHER)) return;
        int rank = CreationistAdaptations.rank(player, AIR);
        if (rank == 0 || !Railhead.access(player, AIR, player.blockPosition(), false)) return;
        ItemStack tank = BacktankUtil.getAllWithAir(player).stream().filter(stack -> BacktankUtil.getAir(stack) >= 10)
                .findFirst().orElse(ItemStack.EMPTY);
        if (tank.isEmpty()) {
            Railhead.tell(player, "Backtank Brake needs 10 air.");
            return;
        }
        Vec3 velocity;
        if (player.isPassenger()) {
            if (rank < 3 || !(player.getVehicle() instanceof AbstractContraptionEntity ride)
                    || ride.getControllingPlayer().filter(player.getUUID()::equals).isPresent()
                    || ride.getContraption().getSeatOf(player.getUUID()) == null) return;
            Vec3 away = player.getLookAngle().multiply(1, 0, 1).normalize().scale(0.55);
            velocity = ride.getContactPointMotion(player.position()).add(away).add(0, 0.55, 0);
            player.stopRiding();
            if (player.isPassenger()) return;
        } else {
            Seat seat = rank >= 2 ? aimedSeat(player) : null;
            if (seat != null) {
                seat.ride.addSittingPassenger(player, seat.index);
                if (player.getVehicle() != seat.ride) {
                    seat.ride.getContraption().getSeatMapping().remove(player.getUUID());
                    return;
                }
                velocity = seat.motion;
            } else {
                if (player.onGround() || !player.isFallFlying() && player.fallDistance <= 0 && player.getDeltaMovement().y >= 0) return;
                velocity = Vec3.ZERO;
            }
        }
        VENTING.set(player);
        try {
            BacktankUtil.consumeAir(player, tank, 10);
        } finally {
            VENTING.remove();
        }
        player.getCooldowns().addCooldown(Items.FEATHER, 20);
        if (player.isFallFlying()) player.stopFallFlying();
        player.fallDistance = 0;
        player.setDeltaMovement(velocity);
        player.hurtMarked = true;
        player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(), 10, .3, .2, .3, .04);
    }

    private static Seat aimedSeat(ServerPlayer player) {
        Vec3 eyes = player.getEyePosition();
        Vec3 end = eyes.add(player.getLookAngle().scale(8));
        var level = player.serverLevel();
        if (!level.hasChunksAt(player.blockPosition(), BlockPos.containing(end))) return null;
        double best = 64;
        Seat closest = null;
        for (var ride : level.getEntitiesOfClass(AbstractContraptionEntity.class, new AABB(eyes, end).inflate(1))) {
            var machine = ride.getContraption();
            if (!ride.isAlive() || machine == null || machine.getSeats().size() > 128) continue;
            for (int index = 0; index < machine.getSeats().size(); index++) {
                if (machine.getSeatMapping().containsValue(index)) continue;
                Vec3 center = ride.toGlobalVector(Vec3.atCenterOf(machine.getSeats().get(index)), 1);
                double distance = eyes.distanceToSqr(center);
                if (distance >= best || AABB.ofSize(center, 1.4, 1.4, 1.4).clip(eyes, end).isEmpty()
                        || !Railhead.access(player, AIR, BlockPos.containing(center), false)
                        || level.clip(new ClipContext(eyes, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
                Vec3 motion = ride.getContactPointMotion(center);
                if (motion.lengthSqr() < 1e-6) continue;
                best = distance;
                closest = new Seat(ride, index, motion);
            }
        }
        return closest;
    }
}
