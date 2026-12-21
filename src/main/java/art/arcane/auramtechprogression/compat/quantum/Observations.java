package art.arcane.auramtechprogression.compat.quantum;

import art.arcane.auramtechprogression.mixin.quantum.ObservationAccess;
import com.acikek.qcraft.block.qblock.QBlock;
import com.acikek.qcraft.item.Goggles;
import com.acikek.qcraft.world.state.QBlockData;
import com.acikek.qcraft.world.state.location.QBlockLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

import static art.arcane.auramtechprogression.compat.quantum.QuantumAdaptations.Perk.*;
import static art.arcane.auramtechprogression.compat.quantum.QuantumAdaptations.permits;
import static art.arcane.auramtechprogression.compat.quantum.QuantumControls.tell;

final class Observations {
    private record Mark(Vec3 feet, QBlock.Face face) {}
    private record Watch(QBlockLocation here, QBlockLocation other, Vec3 angle, boolean queue, long deadline) {}
    private final Map<QBlockLocation, Mark> marks = new LinkedHashMap<>();
    private final Map<QBlockLocation, Long> holds = new LinkedHashMap<>();
    private Watch watch;

    void use(ServerPlayer player, QBlockData data, BlockPos pos, Direction side, Item item, int rank) {
        var here = data.locations.get(pos).orElse(null);
        if (item == Items.COMPASS) scan(player, data);
        else if (item == Items.MAP && rank >= 3) route(player, data);
        else if (item == Items.STRING && rank >= 3) {
            holds.clear();
            tell(player, "Released your row. Other observers keep their view.");
        } else if (here == null) tell(player, "Choose a programmed qBlock.");
        else if (item == Items.BOOK && side != null) tell(player, side + ": " + here.faces.get(QBlock.Face.from(side).index));
        else if (item == Items.PAPER && rank >= 2) {
            if (marks.remove(here) != null) tell(player, "Viewing angle removed.");
            else if (marks.size() < 8) {
                var face = here.getClosestFace(here.getBetween(player.getEyePosition()));
                marks.put(here, new Mark(player.position(), face));
                tell(player, "Watch " + pos.toShortString() + " from " + player.blockPosition().toShortString() + " (" + prediction(here, face) + ").");
            } else tell(player, "Remove a mark first. Limit: eight.");
        } else if (item == Items.CLOCK && rank >= 2) {
            if (!here.observed || !looking(player, here) || !allowedPair(player, data, here, false)) {
                tell(player, "Look at the observed end first.");
            } else if (holds.size() < (rank == 2 ? 1 : 16) || holds.containsKey(here)) {
                holds.put(here, player.level().getGameTime() + 200);
                tell(player, "Face held for ten seconds after you look away.");
            } else tell(player, "No free holds.");
        } else if (item == Items.GLASS_PANE || item == Items.BELL && rank >= 2 || item == Items.REPEATER && rank >= 3) {
            var other = data.frequencies.counterpart(here);
            if (other == null || !allowedPair(player, data, here, true)) {
                tell(player, "Keep both ends loaded and within 32 blocks.");
                return;
            }
            tell(player, status(player, here) + " | " + status(player, other));
            if (item != Items.GLASS_PANE) {
                boolean queue = item == Items.REPEATER;
                watch = new Watch(here, other, here.getBetween(player.getEyePosition()), queue, player.level().getGameTime() + 1200);
                tell(player, queue ? "Observation queued." : "Bell armed.");
            }
        }
    }

    private static boolean allowedPair(ServerPlayer player, QBlockData data, QBlockLocation here, boolean twin) {
        var other = data.frequencies.counterpart(here);
        var perk = twin ? PAIR : IMPRINT;
        return permits(player, perk, 1, here.pos, true) && (other == null || permits(player, perk, 1, other.pos, true));
    }

    private static String prediction(QBlockLocation here, QBlock.Face face) {
        return face.direction + ": " + here.faces.get(face.index) + (here.type == QBlock.Type.QUANTUM ? " or " + here.faces.get(face.getOpposite().index) : "");
    }

    private static boolean looking(ServerPlayer player, QBlockLocation here) {
        return !player.isSpectator() && !Goggles.isWearingGoggles(player, Goggles.Type.ANTI_OBSERVATION)
                && here.pos.closerToCenterThan(player.getEyePosition(), player.server.getPlayerList().getSimulationDistance() * 16)
                && ObservationAccess.visible(player, here.getBetween(player.getEyePosition()));
    }

    private static String status(ServerPlayer player, QBlockLocation here) {
        boolean watched = ObservationAccess.observer(player.serverLevel(), here) != null
                || player.serverLevel().players().stream().anyMatch(other -> looking(other, here));
        return here.pos.toShortString() + (watched ? " watched" : here.observed ? " held" : " clear");
    }

    private static void scan(ServerPlayer player, QBlockData data) {
        int count = 0;
        for (var pos : BlockPos.withinManhattan(player.blockPosition(), 6, 6, 6)) {
            var here = data.locations.get(pos).orElse(null);
            if (here == null || !data.isUnobserved(here) || !permits(player, MINE, 1, pos, false)) continue;
            tell(player, pos.toShortString() + " " + prediction(here, here.getClosestFace(here.getBetween(player.getEyePosition()))));
            if (++count == 8) break;
        }
        if (count == 0) tell(player, "No free faces nearby.");
    }

    private void route(ServerPlayer player, QBlockData data) {
        var from = player.position();
        int budget = 96;
        for (var entry : marks.entrySet()) {
            var here = entry.getKey();
            var mark = entry.getValue();
            if (data.locations.get(here.pos).orElse(null) != here || !permits(player, MINE, 3, here.pos, false)) {
                marks.clear();
                tell(player, "The route changed. Mark it again.");
                return;
            }
            int steps = Math.max(1, (int) Math.ceil(from.distanceTo(mark.feet) * 2));
            for (int step = 1; step <= steps; step++) {
                var point = from.lerp(mark.feet, step / (double) steps);
                var between = here.getBetween(point.add(0, player.getEyeHeight(), 0));
                if (--budget < 0 || here.getClosestFace(between) != mark.face || !player.level().hasChunkAt(BlockPos.containing(point))
                        || !player.level().noCollision(player, player.getBoundingBox().move(point.subtract(player.position())))) {
                    tell(player, "Route stops before " + BlockPos.containing(point).toShortString() + ". Mark a shorter, clear approach on the same side.");
                    return;
                }
                player.serverLevel().sendParticles(player, ParticleTypes.END_ROD, false, point.x, point.y + 0.15, point.z, 1, 0, 0, 0, 0);
            }
            tell(player, "Walk to " + BlockPos.containing(mark.feet).toShortString() + " facing " + here.pos.toShortString() + ".");
            from = mark.feet;
        }
    }

    boolean held(ServerPlayer player, QBlockLocation location) {
        var until = holds.get(location);
        return until != null && until > player.level().getGameTime() && permits(player, IMPRINT, 2, location.pos, true)
                && allowedPair(player, QBlockData.get(player.serverLevel()), location, false);
    }

    void tick(ServerPlayer player) {
        if (holds.isEmpty() && watch == null) return;
        var level = player.serverLevel();
        var data = QBlockData.get(level);
        holds.keySet().removeIf(here -> data.locations.get(here.pos).orElse(null) != here || !here.observed || !held(player, here));
        holds.replaceAll((here, until) -> looking(player, here) ? level.getGameTime() + 200 : until);
        if (watch == null) return;
        var here = watch.here;
        if (level.getGameTime() >= watch.deadline || data.locations.get(here.pos).orElse(null) != here
                || data.frequencies.counterpart(here) != watch.other || !allowedPair(player, data, here, true)
                || !permits(player, PAIR, watch.queue ? 3 : 2, here.pos, true)) {
            watch = null;
        } else if (data.isUnobserved(here)) {
            var request = watch;
            watch = null;
            if (request.queue) data.observe(here, level, here.type.pickFace(here, request.angle, level.random), QBlock.Observation.PLAYER, null);
            else {
                level.playSound(null, here.pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1, 1);
                tell(player, "Both ends clear.");
            }
        }
    }
}
