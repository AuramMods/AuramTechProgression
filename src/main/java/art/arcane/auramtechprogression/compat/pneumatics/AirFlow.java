package art.arcane.auramtechprogression.compat.pneumatics;

import net.minecraft.world.phys.Vec3;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

final class AirFlow {
    private AirFlow() {}

    record Tank(IntSupplier air, IntConsumer change, int capacity) {}

    static int transfer(Tank source, Tank destination, int limit, int reserve) {
        if (source == null || destination == null || source == destination || reserve < 0) return 0;
        int before = source.air.getAsInt();
        int previous = destination.air.getAsInt();
        int amount = Math.min(limit, Math.min(before - reserve, destination.capacity - previous));
        if (before <= reserve || amount <= 0) return 0;
        source.change.accept(-amount);
        int spent = before - source.air.getAsInt();
        if (spent <= 0) return 0;
        destination.change.accept(spent);
        int accepted = destination.air.getAsInt() - previous;
        if (accepted < spent) source.change.accept(spent - accepted);
        return accepted;
    }

    static int excess(int air, int volume, float threshold) {
        return Math.max(0, air - (int) (volume * Math.max(0, threshold)));
    }

    static Vec3 motion(Vec3 look, int side, Vec3 gust, float strength) {
        if (side != 0) return new Vec3(-look.z, 0, look.x).normalize().scale(.55 * side);
        if (strength < 1.2F || gust.dot(look) < .7) return Vec3.ZERO;
        return gust.scale(Math.min(1, strength * .5));
    }
}
