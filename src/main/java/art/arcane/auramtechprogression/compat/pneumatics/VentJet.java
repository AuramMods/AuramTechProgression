package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auramprogression.visibility.VisibilityShape;
import net.minecraft.world.phys.Vec3;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

record VentJet(VisibilityShape lane, long started) {
    static final int TAP = 50;
    static final int PULSE = 10;
    static final int PULSE_TICKS = 4;
    static final int TAP_TICKS = 20;

    enum Step { STOP, PREPAID, RENEW }

    boolean braced(long now) {
        return now - started >= PULSE_TICKS;
    }

    Step step(long now, Vec3 eye, int rank) {
        if (rank < 3 || lane.rank() < 3 || eye.distanceToSqr(lane.start()) > 1 || now > lane.expires()) return Step.STOP;
        return now < lane.expires() ? Step.PREPAID : Step.RENEW;
    }

    static boolean debit(int cost, IntSupplier air, IntConsumer change) {
        int before = air.getAsInt();
        if (cost <= 0 || before < cost) return false;
        change.accept(-cost);
        return air.getAsInt() == before - cost;
    }

    static int remainingTicks(int stored) {
        return Math.max(0, stored) / PULSE * PULSE_TICKS;
    }

    static Vec3 sweep(VisibilityShape lane, Vec3 point, Vec3 motion, boolean arrow) {
        if (lane.rank() < 2) return null;
        Vec3 axis = lane.end().subtract(lane.start()).normalize();
        if (arrow && motion.dot(axis) >= -0.01) return null;
        if (!lane.contains(point)) {
            if (!arrow || motion.lengthSqr() > 64) return null;
            int samples = (int) Math.ceil(motion.length() * 5);
            boolean enters = false;
            for (int step = 1; step <= samples; step++) {
                if (lane.contains(point.add(motion.scale((double) step / samples)))) {
                    enters = true;
                    break;
                }
            }
            if (!enters) return null;
        }
        Vec3 side = axis.cross(Math.abs(axis.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        if (side.dot(point.subtract(lane.start())) < 0) side = side.reverse();
        return arrow ? side.scale(Math.max(0.8, motion.length())).add(0, 0.1, 0) : side.scale(0.65).add(0, 0.22, 0);
    }
}
