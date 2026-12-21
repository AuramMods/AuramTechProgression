package art.arcane.auramtechprogression.compat.draconicevolution;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations.*;

final class DragonsEye {
    private record Shot(UUID id, Vec3 velocity, long end, boolean line) {
        AbstractArrow arrow(ServerPlayer player) {
            return player.serverLevel().getEntity(id) instanceof AbstractArrow arrow && arrow.isAlive()
                    && arrow.getOwner() == player ? arrow : null;
        }

        void fire(ServerPlayer player, Monster target) {
            var arrow = arrow(player);
            if (arrow == null) return;
            if (target == null) arrow.setDeltaMovement(velocity);
            else {
                Vec3 aim = target.getBoundingBox().getCenter().subtract(arrow.position());
                arrow.shoot(aim.x, aim.y, aim.z, (float) velocity.length(), 0);
            }
            arrow.hasImpulse = true;
        }
    }

    private final List<Shot> shots = new ArrayList<>();

    void hang(ServerPlayer player, AbstractArrow arrow, boolean line) {
        if (shots.size() >= 6 || !line && shots.stream().anyMatch(shot -> !shot.line)) return;
        Vec3 start = arrow.position();
        Vec3 forward = arrow.getDeltaMovement().normalize();
        Vec3 end = start.add(forward.scale(6));
        if (!access(player, Perk.BOW, net.minecraft.core.BlockPos.containing(end))) return;
        Vec3 point = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getLocation().subtract(forward.scale(.5));
        if (point.distanceToSqr(start) < 1 || !access(player, Perk.BOW, net.minecraft.core.BlockPos.containing(point))) return;
        shots.add(new Shot(arrow.getUUID(), arrow.getDeltaMovement(), player.level().getGameTime() + 600, line));
        arrow.setPos(point);
        arrow.setDeltaMovement(Vec3.ZERO);
        arrow.hasImpulse = true;
        DraconicField.tell(player, line ? "Tripline shot ready." : "Arrow on watch.");
    }

    boolean mark(ServerPlayer player, Monster target) {
        return shots.removeIf(shot -> {
            var arrow = shot.arrow(player);
            if (arrow == null || arrow.distanceToSqr(target) > 576 || !access(player, Perk.BOW, arrow.blockPosition())
                    || shot.line && benefit(player, Perk.BOW) != 3) return false;
            shot.fire(player, target);
            return true;
        });
    }

    void tick(ServerPlayer player) {
        if (shots.isEmpty()) return;
        int rank = benefit(player, Perk.BOW);
        Vec3 previous = null;
        Monster crossed = null;
        for (var iterator = shots.iterator(); iterator.hasNext();) {
            Shot shot = iterator.next();
            AbstractArrow arrow = shot.arrow(player);
            if (arrow == null || !arrow.level().noCollision(arrow, arrow.getBoundingBox())) {
                iterator.remove();
                continue;
            }
            if (player.level().getGameTime() >= shot.end || rank < (shot.line ? 3 : 1)
                    || !access(player, Perk.BOW, arrow.blockPosition())) {
                shot.fire(player, null);
                iterator.remove();
                continue;
            }
            arrow.setDeltaMovement(Vec3.ZERO);
            arrow.hasImpulse = true;
            Vec3 end = arrow.position();
            if (player.tickCount % 5 == 0) player.serverLevel().sendParticles(ParticleTypes.END_ROD, end.x, end.y, end.z, 1, 0, 0, 0, 0);
            Vec3 start = shot.line && previous != null ? previous : end;
            if (shot.line) previous = end;
            if (shot.line && (start == end || start.distanceToSqr(end) > 576)) continue;
            for (Monster target : player.level().getEntitiesOfClass(Monster.class, new AABB(start, end).inflate(2.5))) {
                if (!target.isAlive() || !access(player, Perk.BOW, target.blockPosition())) continue;
                var bounds = target.getBoundingBox().inflate(.75, 1.5, .75);
                if (shot.line) {
                    if (!bounds.contains(start) && bounds.clip(start, end).isEmpty()) continue;
                    crossed = target;
                } else {
                    shot.fire(player, target);
                    iterator.remove();
                }
                break;
            }
        }
        if (crossed != null) {
            for (Shot shot : shots) if (shot.line) shot.fire(player, crossed);
            shots.removeIf(Shot::line);
        }
    }
}
