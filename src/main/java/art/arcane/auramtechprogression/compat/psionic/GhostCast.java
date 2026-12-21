package art.arcane.auramtechprogression.compat.psionic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import vazkii.psi.api.internal.Vector3;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.api.spell.SpellPiece;
import vazkii.psi.api.spell.SpellRuntimeException;
import vazkii.psi.common.spell.operator.entity.PieceOperatorEntityRaycast;
import vazkii.psi.common.spell.operator.vector.PieceOperatorVectorRaycast;
import vazkii.psi.common.spell.selector.entity.PieceSelectorSuccessCounter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static art.arcane.auramtechprogression.compat.psionic.PsiControls.tell;

final class GhostCast {
    record Trace(List<String> steps, List<Vec3> points, String failure) {
        boolean miss() {
            return failure != null && (failure.endsWith(SpellRuntimeException.NULL_TARGET) || failure.endsWith(SpellRuntimeException.NULL_VECTOR));
        }

        void show(ServerPlayer player) {
            Vec3 from = player.getEyePosition();
            int remaining = 100;
            for (var to : points) {
                if (remaining <= 0 || to.distanceToSqr(player.position()) > 1024) break;
                int samples = Math.min(remaining, 1 + (int) (from.distanceTo(to) * 2));
                for (int step = 1; step <= samples; step++) {
                    var point = from.lerp(to, (double) step / samples);
                    player.serverLevel().sendParticles(player, ParticleTypes.END_ROD, false, point.x, point.y, point.z, 1, 0, 0, 0, 0);
                }
                remaining -= samples;
                from = to;
            }
            tell(player, "Ghost: " + (failure != null ? failure : steps.isEmpty() ? "No active pieces." : steps.get(steps.size() - 1)));
        }
    }

    private Trace frozen;
    private int index;

    void use(ServerPlayer player, Item item, ItemStack cad, int rank) {
        if (item == Items.FEATHER) {
            if (rank >= 2 && frozen != null && !frozen.steps.isEmpty()) {
                tell(player, (index + 1) + "/" + frozen.steps.size() + " " + frozen.steps.get(index));
                index = (index + 1) % frozen.steps.size();
            }
            return;
        }
        if (item == Items.COMPASS && rank < 3 || item == Items.BOOK && rank < 2) return;
        var context = PsiControls.context(player, cad, PsiControls.selected(cad));
        if (context == null) {
            tell(player, "Select a compiled spell within your CAD's limits.");
            return;
        }
        ArmorStand dummy = null;
        if (item == Items.COMPASS) {
            var pos = PsiControls.aim(player);
            if (!PsiControls.permitted(player, BlockPos.containing(pos), false)) return;
            dummy = new ArmorStand(player.level(), pos.x, pos.y, pos.z);
            context.attackedEntity = dummy;
            context.attackingEntity = dummy;
            context.setFocalPoint(dummy);
            tell(player, "Ghost target: " + describe(pos));
        }
        var trace = trace(context, dummy);
        trace.show(player);
        if (item == Items.BOOK || item == Items.COMPASS) {
            frozen = trace;
            index = 0;
        }
    }

    private static String describe(Object value) {
        if (value instanceof Entity entity) return entity.getName().getString() + " at " + describe(entity.position());
        if (value instanceof Vector3 vector) return describe(vector.toVec3D());
        if (value instanceof Vec3 pos) return String.format(Locale.ROOT, "%.2f, %.2f, %.2f", pos.x, pos.y, pos.z);
        if (value instanceof List<?> list) return list.size() + " entries";
        return value == null ? "no result" : value.toString();
    }

    private static Object raycast(SpellPiece piece, SpellContext context, ArmorStand dummy) throws SpellRuntimeException {
        var origin = (Vector3) piece.getRawParamValue(context, piece.params.get("psi.spellparam.position"));
        var ray = (Vector3) piece.getRawParamValue(context, piece.params.get("psi.spellparam.ray"));
        var maximum = (Number) piece.getRawParamValue(context, piece.params.get("psi.spellparam.max"));
        double length = maximum == null ? 32 : Math.max(-32, Math.min(32, maximum.doubleValue()));
        var start = origin.toVec3D();
        var direction = piece instanceof PieceOperatorVectorRaycast ? ray.copy().normalize() : ray;
        var end = start.add(direction.toVec3D().scale(length));
        var area = new AABB(start, end).inflate(1);
        double distance = start.distanceToSqr(end);
        if (!Double.isFinite(distance) || distance > 1024.0001 || !context.caster.level().hasChunksAt(
                BlockPos.containing(area.minX, area.minY, area.minZ), BlockPos.containing(area.maxX, area.maxY, area.maxZ)))
            throw new SpellRuntimeException("outside loaded range");
        if (dummy == null) return piece.execute(context);
        if (dummy.getBoundingBox().inflate(0.4).clip(start, end).isEmpty()) throw new SpellRuntimeException("ray misses ghost");
        return piece instanceof PieceOperatorEntityRaycast ? dummy : new Vector3(dummy.position());
    }

    static Trace trace(SpellContext context, ArmorStand dummy) {
        var steps = new ArrayList<String>();
        var points = new ArrayList<Vec3>();
        var actions = context.cspell.actions;
        for (int index = actions.size() - 1; index >= 0; index--) {
            var piece = actions.get(index).piece;
            var label = (piece.x + 1) + "," + (piece.y + 1) + " " + piece.registryKey + ": ";
            try {
                var inputs = new ArrayList<String>();
                for (var param : piece.params.values()) {
                    var value = piece.getRawParamValue(context, param);
                    if (value == null) {
                        if (!param.canDisable) throw new SpellRuntimeException("missing " + param.name);
                        continue;
                    }
                    if (value instanceof Vector3 vector && param.name.equals("psi.spellparam.position")
                            && (!context.isInRadius(vector) || !context.caster.level().hasChunkAt(vector.toBlockPos())))
                        throw new SpellRuntimeException("outside loaded range");
                    if (piece.getPieceType().isTrick()) {
                        inputs.add(describe(value));
                        if (value instanceof Vector3 vector) points.add(vector.toVec3D());
                        if (value instanceof Entity entity) points.add(entity.position());
                    }
                }
                if (piece.getPieceType().isTrick()) {
                    steps.add(label + "would use " + inputs);
                    continue;
                }
                if (piece instanceof PieceSelectorSuccessCounter || !piece.getClass().getPackageName().startsWith("vazkii.psi.common.spell.")) {
                    steps.add(label + "not simulated");
                    continue;
                }
                Object result = piece instanceof PieceOperatorEntityRaycast || piece instanceof PieceOperatorVectorRaycast
                        ? raycast(piece, context, dummy) : piece.execute(context);
                context.evaluatedObjects[piece.x][piece.y] = result;
                steps.add(label + describe(result));
                if (result instanceof Entity entity) points.add(entity.position());
                if (result instanceof Vector3 vector && (piece instanceof PieceOperatorVectorRaycast || vector.toVec3D().lengthSqr() > 1))
                    points.add(vector.toVec3D());
            } catch (SpellRuntimeException | RuntimeException problem) {
                var error = label + problem.getMessage();
                steps.add(error);
                return new Trace(steps, points, error);
            }
        }
        return new Trace(steps, points, null);
    }
}
