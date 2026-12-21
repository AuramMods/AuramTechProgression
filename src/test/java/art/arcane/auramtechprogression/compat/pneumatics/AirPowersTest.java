package art.arcane.auramtechprogression.compat.pneumatics;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static art.arcane.auramtechprogression.compat.pneumatics.AirFlow.*;
import static org.junit.Assert.assertEquals;

public class AirPowersTest {
    @Test
    public void hoseHonorsTankRoomReserveAndPulseLimit() {
        var balance = new AtomicInteger(900);
        var received = new AtomicInteger();
        var source = new Tank(balance::get, balance::addAndGet, 1000);
        var tool = new Tank(received::get, received::addAndGet, 300);
        assertEquals(250, transfer(source, tool, 250, 500));
        assertEquals(50, transfer(source, tool, 250, 500));
        assertEquals(0, transfer(source, tool, 250, 500));
        assertEquals(300, received.get());
        received.set(0);
        assertEquals(100, transfer(source, tool, 250, 500));
        assertEquals(0, transfer(source, tool, 250, 500));
        assertEquals(500, balance.get());
    }

    @Test
    public void rejectedAirReturnsToTheSameCanister() {
        var balance = new AtomicInteger(100);
        var received = new AtomicInteger();
        var source = new Tank(balance::get, balance::addAndGet, 1000);
        var tool = new Tank(received::get, amount -> received.addAndGet(Math.min(amount, 15)), 1000);
        assertEquals(15, transfer(source, tool, 250, 0));
        assertEquals(85, balance.get());
        assertEquals(0, transfer(source, source, 250, 0));
        assertEquals(0, transfer(source, null, 250, 0));
        assertEquals(0, transfer(source, tool, 250, -1));
        assertEquals(100, balance.get() + received.get());
    }

    @Test
    public void onlyPositiveExcessVentsAndLinkedBoardsActEarlier() {
        assertEquals(0, excess(3750, 1000, 3.8F));
        assertEquals(150, excess(3750, 1000, 3.6F));
        assertEquals(200, excess(4000, 1000, 3.8F));
        assertEquals(0, excess(-100, 1000, 0));
    }

    @Test
    public void bootsKickAcrossAimAndBrakeOnTurningOutOfWind() {
        var forward = new Vec3(0, 0, 1);
        assertEquals(Vec3.ZERO, motion(forward, 0, forward, .9F));
        assertEquals(new Vec3(-.55, 0, 0), motion(forward, 1, forward, 1.5F));
        assertEquals(.55, motion(forward, -1, forward, 1.5F).x, .0001);
        assertEquals(.75, motion(forward, 0, forward, 1.5F).z, .0001);
        assertEquals(Vec3.ZERO, motion(new Vec3(1, 0, 0), 0, forward, 1.5F));
    }
}
