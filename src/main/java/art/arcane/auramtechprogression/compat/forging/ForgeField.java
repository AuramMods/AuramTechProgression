package art.arcane.auramtechprogression.compat.forging;

import art.arcane.auramtechprogression.compat.field.FieldActions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.library.tools.helper.ToolDamageUtil;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.library.tools.part.IToolPart;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.*;
import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.Perk.*;

final class ForgeField extends FieldActions {
    private static Function<ServerPlayer, ForgeField> sessions;
    final QuarryCut cut = new QuarryCut();
    final MoltenEdge edge = new MoltenEdge();
    private record Pin(Monster target, BlockPos wall, Vec3 at, ItemStack armor, long expires) {}
    private record Anchor(BlockPos block, Vec3 at) {}
    private record Line(Anchor first, Anchor last, long expires, Set<Monster> trapped) {}
    private record Bounce(ItemStack boots, Vec3 velocity, boolean slam, long expires) {}
    private Pin pin;
    private long armedUntil = -1;
    private Projectile arrow;
    private Vec3 origin;
    private Line line;
    private Bounce bounce;
    private long wallCooldown;
    private long landed = -1;

    static void install() {
        sessions = install("forging:field", ForgeField::new);
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, MoltenEdge::drop);
        bus.addListener(EventPriority.LOWEST, MoltenEdge::strike);
        bus.addListener(EventPriority.LOWEST, ForgeField::impact);
        bus.addListener(EventPriority.HIGHEST, ForgeField::fall);
    }

    static ForgeField session(ServerPlayer player) { return sessions.apply(player); }

    static boolean cutting(ServerPlayer player) {
        var field = session(player);
        return field != null && field.cut.cutting();
    }

    @Override protected Action action(ServerPlayer player) {
        var hand = player.getMainHandItem();
        var off = player.getOffhandItem();
        boolean sneak = player.isShiftKeyDown();
        if (hand.is(Items.IRON_NUGGET) && rank(player, PLATE) > 0) {
            if (pin != null && rank(player, PLATE) >= 3) return new Action("Recall plate", () -> recall(player));
            var target = entity(player);
            if (target instanceof Monster mob && rank(player, PLATE) >= 2) return new Action("Pin: 8 wear", () -> pin(player, mob));
            return new Action("Break away: 8 wear", () -> shed(player));
        }
        if (hand.is(TinkerTags.Items.MODIFIABLE) && !ToolDamageUtil.isBroken(hand)) {
            var shape = QuarryCut.Shape.of(off);
            var hit = block(player, false);
            if (hit != null && shape != null && hand.is(TinkerTags.Items.HARVEST) && rank(player, CADENCE) >= shape.minimum)
                return new Action("Cut: " + shape + " (normal wear)", () -> cut.use(player, hit.getBlockPos(), hit.getDirection(), shape));
            if (off.getItem() instanceof IToolPart || off.is(Items.PAPER) || off.isEmpty() && hand.hasTag() && hand.getTag().contains(FieldParts.SPARE)) {
                if (rank(player, PATCH) > 0) return new Action("Fit parts", () -> FieldParts.swap(player, off.is(Items.PAPER)));
            }
            if (hit != null && rank(player, TEMPER) > 0) {
                var pos = hit.getBlockPos();
                if (off.is(Items.BLAZE_POWDER) && sneak && rank(player, TEMPER) == 3)
                    return new Action("Hot wall: spend coat", () -> edge.cast(player, pos.relative(hit.getDirection())));
                if (permitted(player, pos, true) && player.level().getBlockEntity(pos) != null)
                    return new Action(sneak ? "Armor coat: 90 mB" : "Smelting coat: 90 mB", () -> MoltenEdge.dip(player, pos, hit.getDirection()));
            }
            if (hand.is(TinkerTags.Items.RANGED) && rank(player, DRAW) > 0) {
                if (sneak && rank(player, DRAW) >= 3) return new Action("Snap cord", () -> snap(player));
                return new Action("Tie next arrow: 1 string", () -> arm(player));
            }
        }
        if (!player.onGround() && ForgingProgress.boots(player.getItemBySlot(EquipmentSlot.FEET)) && rank(player, TREAD) > 0)
            return new Action(sneak ? "Slime slam: 2 wear" : "Slime bounce: 2 wear", () -> aim(player));
        return null;
    }

    void arm(ServerPlayer player) {
        if (!permits(player, DRAW, 1, player.blockPosition(), false)) return;
        armedUntil = player.level().getGameTime() + 400;
        tell(player, "Fire within 20 seconds. The shot costs one string from your inventory, even on a miss.");
    }

    static void shot(ServerPlayer player, Projectile shot) {
        var session = session(player);
        if (session == null || session.armedUntil < player.level().getGameTime() || !(shot instanceof AbstractArrow)
                || !permits(player, DRAW, 1, player.blockPosition(), false)) return;
        for (var stack : player.getInventory().items) {
            if (!stack.is(Items.STRING)) continue;
            stack.shrink(1);
            session.armedUntil = -1;
            session.arrow = shot;
            session.origin = player.position().add(0, .35, 0);
            return;
        }
    }

    private static void impact(ProjectileImpactEvent event) {
        if (!(event.getProjectile().getOwner() instanceof ServerPlayer player) || !(event.getRayTraceResult() instanceof BlockHitResult hit)) return;
        var session = session(player);
        if (session == null || session.arrow != event.getProjectile()) return;
        session.arrow = null;
        var anchor = new Anchor(hit.getBlockPos(), hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.06)));
        var from = session.line != null && rank(player, DRAW) >= 2 ? session.line.last : new Anchor(null, session.origin);
        var next = new Line(from, anchor, player.level().getGameTime() + 600, new HashSet<>());
        if (valid(player, next)) session.line = next;
    }

    private static boolean clear(ServerPlayer player, Vec3 from, Vec3 to, Perk perk, int required) {
        double length = from.distanceTo(to);
        var area = new AABB(from, to);
        if (length > 16 || length < .1 || !player.level().hasChunksAt(BlockPos.containing(area.minX, area.minY, area.minZ),
                BlockPos.containing(area.maxX, area.maxY, area.maxZ))) return false;
        int steps = (int) Math.ceil(length * 2);
        for (int step = 0; step <= steps; step++) {
            if (!permits(player, perk, required, BlockPos.containing(from.lerp(to, (double)step / steps)), true)) return false;
        }
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    private static boolean valid(ServerPlayer player, Line wire) {
        if (wire == null || wire.expires < player.level().getGameTime()) return false;
        for (var anchor : new Anchor[]{wire.first, wire.last}) {
            if (anchor.block != null && (!permits(player, DRAW, 1, anchor.block, true) || player.level().isEmptyBlock(anchor.block))) return false;
        }
        return clear(player, wire.first.at, wire.last.at, DRAW, wire.first.block == null ? 1 : 2);
    }

    void snap(ServerPlayer player) {
        if (rank(player, DRAW) < 3 || !valid(player, line)) return;
        for (var mob : line.trapped) {
            if (near(player, mob, DRAW, 3) && intersects(mob, line.first.at, line.last.at)) launch(player, mob);
        }
        line = null;
    }

    private static void launch(ServerPlayer player, Monster mob) {
        var away = mob.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        mob.push(away.x * 1.4, .9, away.z * 1.4);
        mob.hurtMarked = true;
    }

    private static boolean intersects(Monster mob, Vec3 start, Vec3 end) {
        var bounds = mob.getBoundingBox().inflate(.2);
        return bounds.contains(start) || bounds.contains(end) || bounds.clip(start, end).isPresent();
    }

    private static boolean near(ServerPlayer player, Monster mob, Perk perk, int minimum) {
        return mob.isAlive() && mob.level() == player.level() && !player.isAlliedTo(mob) && permits(player, perk, minimum, mob.blockPosition(), true);
    }

    private static boolean spend(ServerPlayer player, ItemStack gear, int cost) {
        if (gear.isEmpty() || gear.getMaxDamage() - gear.getDamageValue() < cost) return false;
        var tool = ToolStack.from(gear);
        int old = tool.getDamage();
        ToolDamageUtil.directDamage(tool, cost, player, gear);
        return tool.getDamage() == old + cost;
    }

    private static ItemStack plate(ServerPlayer player) {
        for (var armor : player.getArmorSlots()) if (ForgingProgress.plate(armor)) return armor;
        return ItemStack.EMPTY;
    }

    void shed(ServerPlayer player) {
        var start = player.blockPosition();
        if (pin != null || !permits(player, PLATE, 1, start, true)) return;
        var level = player.level();
        var state = level.getBlockState(start);
        if (!player.isPassenger() && !state.is(Blocks.COBWEB) && !state.is(Blocks.POWDER_SNOW)
                && !level.getBlockState(start.above()).is(Blocks.COBWEB)) return;
        for (var direction : Direction.Plane.HORIZONTAL) {
            var pos = start.relative(direction);
            if (!permits(player, PLATE, 1, pos, true) || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())
                    || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                    || !level.noCollision(player, player.getBoundingBox().move(pos.subtract(start)))) continue;
            if (!spend(player, plate(player), 8)) return;
            player.stopRiding();
            player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
            return;
        }
    }

    void pin(ServerPlayer player, Monster mob) {
        if (pin != null || !near(player, mob, PLATE, 2) || !player.level().hasChunksAt(mob.blockPosition().offset(-4, 0, -4),
                mob.blockPosition().offset(4, 0, 4)) || !player.hasLineOfSight(mob)) return;
        var armor = plate(player);
        var away = mob.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        var hit = player.level().clip(new ClipContext(mob.getEyePosition(), mob.getEyePosition().add(away.scale(3)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || !permits(player, PLATE, 2, hit.getBlockPos(), true)) return;
        var dest = hit.getLocation().subtract(away.scale(mob.getBbWidth() / 2 + .1)).with(Direction.Axis.Y, mob.getY());
        if (!clear(player, mob.getEyePosition(), dest.add(0, mob.getEyeHeight(), 0), PLATE, 2)
                || !player.level().noCollision(mob, mob.getBoundingBox().move(dest.subtract(mob.position()))) || !spend(player, armor, 8)) return;
        pin = new Pin(mob, hit.getBlockPos(), dest, armor, player.level().getGameTime() + 100);
        hold(player);
    }

    private void hold(ServerPlayer player) {
        var mob = pin.target;
        if (pin.expires < player.level().getGameTime() || plate(player) != pin.armor || !near(player, mob, PLATE, 2)
                || !permits(player, PLATE, 2, pin.wall, true) || player.level().isEmptyBlock(pin.wall)
                || mob.distanceToSqr(pin.at) > 9 || !player.level().noCollision(mob, mob.getBoundingBox().move(pin.at.subtract(mob.position())))) { pin = null; return; }
        mob.teleportTo(pin.at.x, pin.at.y, pin.at.z);
        mob.setDeltaMovement(Vec3.ZERO);
        player.serverLevel().sendParticles(ParticleTypes.CRIT, pin.at.x, pin.at.y + 1, pin.at.z, 5, .4, .4, .4, 0);
    }

    void recall(ServerPlayer player) {
        if (pin == null || plate(player) != pin.armor || !near(player, pin.target, PLATE, 3)) return;
        var from = pin.at.add(0, 1, 0);
        var to = player.getEyePosition();
        if (!clear(player, from, to, PLATE, 3)) return;
        pin = null;
        for (var mob : player.level().getEntitiesOfClass(Monster.class, new AABB(from, to).inflate(1))) {
            if (!near(player, mob, PLATE, 3) || !intersects(mob, from, to)) continue;
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 8));
            mob.push(0, -.6, 0);
        }
    }

    void aim(ServerPlayer player) {
        var boots = player.getItemBySlot(EquipmentSlot.FEET);
        var pos = player.blockPosition();
        if (!ForgingProgress.boots(boots) || player.onGround() || player.isPassenger() || player.isFallFlying()
                || !permits(player, TREAD, 1, pos, true)) return;
        var facing = player.getDirection();
        var now = player.level().getGameTime();
        var wall = pos.relative(facing);
        boolean slam = player.isShiftKeyDown() && rank(player, TREAD) >= 3;
        if (!slam && now >= wallCooldown && permits(player, TREAD, 2, wall, true)
                && player.level().getBlockState(wall).isFaceSturdy(player.level(), wall, facing.getOpposite())) {
            if (!spend(player, boots, 2)) return;
            double speed = Math.max(.8, Math.min(2.5, player.getDeltaMovement().horizontalDistance()));
            player.setDeltaMovement(Vec3.atLowerCornerOf(facing.getOpposite().getNormal()).scale(speed).add(0, .75, 0));
            player.hurtMarked = true;
            wallCooldown = now + 8;
            bounce = null;
            return;
        }
        var velocity = player.getLookAngle().multiply(1, 0, 1).normalize().scale(1.3).add(0, .85, 0);
        bounce = new Bounce(boots, velocity, slam, now + 100);
    }

    private static void fall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getDistance() < 1 || !ForgingProgress.boots(player.getItemBySlot(EquipmentSlot.FEET))) return;
        ForgingProgress.landed(player);
        var field = session(player);
        if (field != null && field.bounce != null) field.landed = player.level().getGameTime();
    }

    @Override protected void tick(ServerPlayer player) {
        edge.tick(player);
        if (pin != null) hold(player);
        var level = player.serverLevel();
        if (line != null && !valid(player, line)) line = null;
        if (line != null) {
            var from = line.first.at;
            var to = line.last.at;
            if (level.getGameTime() % 5 == 0) {
                for (int step = 0; step <= 16; step++) {
                    var point = from.lerp(to, step / 16.0);
                    level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z, 1, 0, 0, 0, 0);
                }
            }
            int limit = line.first.block == null ? 1 : 8;
            for (var mob : level.getEntitiesOfClass(Monster.class, new AABB(from, to).inflate(1))) {
                if (line.trapped.size() >= limit) break;
                if (!intersects(mob, from, to) || !near(player, mob, DRAW, 1) || !line.trapped.add(mob)) continue;
                mob.setDeltaMovement(Vec3.ZERO);
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 8));
            }
        }
        if (bounce == null) return;
        if (bounce.expires < level.getGameTime() || player.getItemBySlot(EquipmentSlot.FEET) != bounce.boots) bounce = null;
        if (bounce == null || landed != level.getGameTime() && !player.onGround()) return;
        var jump = bounce;
        bounce = null;
        if (!permits(player, TREAD, jump.slam ? 3 : 1, player.blockPosition(), true) || !spend(player, jump.boots, 2)) return;
        if (jump.slam) {
            for (var mob : level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(5)))
                if (near(player, mob, TREAD, 3) && player.hasLineOfSight(mob)) launch(player, mob);
        } else {
            player.setDeltaMovement(jump.velocity);
            player.hurtMarked = true;
        }
    }
}
