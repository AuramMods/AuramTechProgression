package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations.Perk;
import art.arcane.auramtechprogression.mixin.engineer.StrikeAccess;
import blusunrize.immersiveengineering.common.blocks.metal.ChargingStationBlockEntity;
import blusunrize.immersiveengineering.common.entities.RailgunShotEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.HashMap;
import java.util.Map;

public final class StormRailgun {
    private static final String CHARGE = "AuramStormRound";
    private record Strike(ChargingStationBlockEntity charger, boolean ready) {}
    private record Rod(ServerLevel level, BlockPos pos, long expiry) {}
    private static final Map<ServerPlayer, Strike> stations = new HashMap<>();
    private static final Map<ServerPlayer, Rod> rods = new HashMap<>();

    static boolean tap(ServerPlayer player, ChargingStationBlockEntity charger) {
        var ammo = player.getMainHandItem();
        if (!(FieldKit.is(ammo, "stick_iron") || FieldKit.is(ammo, "stick_steel"))
                || EngineerProgress.owner(charger) != player || FieldKit.rank(player, Perk.CHARGE, charger.getBlockPos()) == 0) return false;
        if (ammo.getCount() != 1 || ammo.hasTag() && ammo.getTag().hasUUID(CHARGE)) return FieldKit.say(player, "Hold one uncharged rod.");
        if (!player.level().getBlockState(charger.getBlockPos().above()).is(Blocks.LIGHTNING_ROD))
            return FieldKit.say(player, "Put a lightning rod on top first.");
        var strike = stations.get(player);
        if (strike == null || strike.charger != charger || !strike.ready) {
            stations.put(player, new Strike(charger, false));
            return FieldKit.say(player, "Waiting for lightning. Tap again after a strike.");
        }
        stations.remove(player);
        ammo.getOrCreateTag().putUUID(CHARGE, player.getUUID());
        ammo.getOrCreateTagElement("display").putString("Name", "{\"text\":\"Storm round\"}");
        return FieldKit.say(player, "Storm round ready.");
    }

    static void strike(EntityJoinLevelEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof LightningBolt bolt) || ((StrikeAccess) bolt).auram$visualOnly()) return;
        for (var player : level.players()) {
            var rod = rods.get(player);
            if (rod == null || rod.level != level || rod.expiry <= level.getGameTime() || !bolt.blockPosition().closerThan(rod.pos, 16)
                    || FieldKit.rank(player, Perk.CHARGE, rod.pos) < 3 || !level.canSeeSky(rod.pos)) continue;
            rods.remove(player);
            bolt.moveTo(Vec3.atBottomCenterOf(rod.pos));
            break;
        }
        for (var player : level.players()) {
            var strike = stations.get(player);
            if (strike == null || strike.ready || EngineerProgress.owner(strike.charger) != player) continue;
            var pos = strike.charger.getBlockPos().above();
            if (pos.equals(bolt.blockPosition().below()) && FieldKit.rank(player, Perk.CHARGE, pos) > 0
                    && level.getBlockState(pos).is(Blocks.LIGHTNING_ROD)) {
                stations.put(player, new Strike(strike.charger, true));
                FieldKit.say(player, "Strike caught. Tap the station with one rod.");
                break;
            }
        }
    }

    private static ServerPlayer shooter(RailgunShotEntity shot) {
        var tag = shot.getAmmo().getTag();
        return tag != null && tag.hasUUID(CHARGE) && shot.getOwner() instanceof ServerPlayer player
                && tag.getUUID(CHARGE).equals(player.getUUID()) ? player : null;
    }

    static void hit(LivingHurtEvent event) {
        if (event.isCanceled() || !(event.getSource().getDirectEntity() instanceof RailgunShotEntity shot)
                || !(event.getEntity() instanceof Monster target)) return;
        var player = shooter(shot);
        if (player == null || player.isAlliedTo(target)) return;
        int rank = FieldKit.rank(player, Perk.CHARGE, target.blockPosition());
        if (rank == 0) return;
        shot.getAmmo().removeTagKey(CHARGE);
        event.setAmount(event.getAmount() + 8);
        arc(player, shot.position(), target.getEyePosition());
        if (rank < 2) return;
        int hits = 0;
        for (var mob : player.level().getEntitiesOfClass(Monster.class, target.getBoundingBox().inflate(6))) {
            if (mob == target || mob.getArmorValue() == 0 || player.isAlliedTo(mob) || mob.distanceToSqr(target) > 36
                    || !target.hasLineOfSight(mob) || !EngineerAdaptations.access(player, Perk.CHARGE, mob.blockPosition())) continue;
            if (mob.hurt(player.damageSources().lightningBolt(), 8)) {
                arc(player, target.getEyePosition(), mob.getEyePosition());
                if (++hits == 2) break;
            }
        }
    }

    private static void arc(ServerPlayer player, Vec3 start, Vec3 end) {
        for (int step = 0; step <= 16; step++) FieldKit.point(player, ParticleTypes.ELECTRIC_SPARK, start.lerp(end, step / 16.0));
    }

    static void impact(ProjectileImpactEvent event) {
        if (event.isCanceled() || !(event.getProjectile() instanceof RailgunShotEntity shot)
                || !(event.getRayTraceResult() instanceof BlockHitResult hit)) return;
        var player = shooter(shot);
        var pos = hit.getBlockPos().above();
        if (player == null || FieldKit.rank(player, Perk.CHARGE, pos) < 3 || !player.level().isEmptyBlock(pos)
                || !player.level().canSeeSky(pos)) return;
        event.setCanceled(true);
        shot.discard();
        rods.put(player, new Rod(player.serverLevel(), pos, player.level().getGameTime() + 6000));
        FieldKit.say(player, "Round planted. Draws the next strike within 16 blocks for five minutes.");
    }

    static void tick(ServerPlayer player) {
        var strike = stations.get(player);
        if (strike != null && (EngineerProgress.owner(strike.charger) != player || FieldKit.rank(player, Perk.CHARGE, strike.charger.getBlockPos()) == 0
                || !player.level().getBlockState(strike.charger.getBlockPos().above()).is(Blocks.LIGHTNING_ROD))) stations.remove(player);
        var rod = rods.get(player);
        if (rod == null) return;
        if (rod.level != player.level() || rod.expiry <= rod.level.getGameTime() || FieldKit.rank(player, Perk.CHARGE, rod.pos) < 3
                || rod.level.isEmptyBlock(rod.pos.below()) || !rod.level.isEmptyBlock(rod.pos)) rods.remove(player);
        else FieldKit.point(player, ParticleTypes.ELECTRIC_SPARK, Vec3.atBottomCenterOf(rod.pos));
    }

    static void clear(ServerPlayer player) {
        rods.remove(player);
        stations.remove(player);
    }
}
