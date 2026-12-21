package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.adapt.api.content.Adaptation;
import art.arcane.adapt.api.content.StatLines;
import art.arcane.auramprogression.visibility.VisibilityShape;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class CompressedVentTest {
    private static final UUID OPERATOR = UUID.randomUUID();
    private static final Vec3 END = new Vec3(8, 0, 0);

    @Test
    public void purchaseAndManualCycleKeyStayCompatible() {
        var perk = PneumaticsAdaptations.Perk.VENT;
        assertEquals("auram:pneumatics/pump_technique", perk.id.toString());
        assertEquals("air/manual_cycle", perk.proof);
        var config = new PneumaticsAdaptations.RankedConfig();
        assertEquals(3, config.maxLevel);
        assertEquals(List.of(3, 3, 4), List.of(1, 2, 3).stream().map(rank ->
                Adaptation.costFor(config.baseCost, config.initialCost, config.costFactor, rank)).toList());
    }

    @Test
    public void ranksExplainControlsAndCostsWithoutTheExhaustionDiscount() {
        for (int rank = 1; rank <= 3; rank++) {
            var lines = new StatLines();
            CompressedVent.stats(rank, lines);
            String text = String.join(" ", lines.lines());
            assertTrue(text.contains("Manual Compressor") && text.contains("Adapt action"));
            assertTrue(text.contains("50 mL") && text.contains("8-block") && text.contains("1 second"));
            assertEquals(rank >= 2, text.contains("loose items") && text.contains("arrows"));
            assertEquals(rank == 3, text.contains("hold") && text.contains("10 mL"));
            assertFalse(text.contains("exhaustion"));
        }
    }

    @Test
    public void onlyOneOperatorFinishingAFullProductiveCycleEarnsCredit() {
        var cycle = new PumpCycle();
        var helper = UUID.randomUUID();
        assertFalse(cycle.step(OPERATOR, 80, 100, true));
        assertFalse(cycle.step(OPERATOR, 0, 20, false));
        assertFalse(cycle.step(helper, 20, 40, false));
        assertFalse(cycle.step(OPERATOR, 40, 100, true));
        assertFalse(cycle.step(OPERATOR, 100, 0, false));
        assertFalse(cycle.step(OPERATOR, 0, 100, false));
        assertFalse(cycle.step(OPERATOR, 0, 50, false));
        assertFalse(cycle.step(helper, 50, 50, false));
        assertTrue(cycle.step(OPERATOR, 50, 100, true));
        assertFalse(cycle.step(OPERATOR, 50, 100, true));
        assertTrue(cycle.step(helper, 0, 100, true));
    }

    @Test
    public void paidTapAndFivePulsesBuyExactlyTwoSeconds() {
        var air = new AtomicInteger(109);
        assertTrue(VentJet.debit(VentJet.TAP, air::get, air::addAndGet));
        assertEquals(59, air.get());
        assertEquals(20, VentJet.remainingTicks(air.get()));
        var jet = new VentJet(VisibilityShape.vent(OPERATOR, Vec3.ZERO, END, 3, VentJet.TAP_TICKS), 0);
        assertFalse(jet.braced(3));
        assertTrue(jet.braced(4));
        for (int tick = 0; tick <= 40; tick++) {
            var step = jet.step(tick, Vec3.ZERO, 3);
            if (tick < 20 || tick % 4 != 0) {
                assertEquals(VentJet.Step.PREPAID, step);
                continue;
            }
            assertEquals(VentJet.Step.RENEW, step);
            assertEquals(tick < 40, VentJet.debit(VentJet.PULSE, air::get, air::addAndGet));
            if (tick < 40) jet = new VentJet(VisibilityShape.vent(OPERATOR, Vec3.ZERO, END, 3, tick + VentJet.PULSE_TICKS), 0);
        }
        assertEquals(9, air.get());
        assertEquals(0, VentJet.remainingTicks(air.get()));
        assertFalse(VentJet.debit(VentJet.TAP, air::get, amount -> fail()));
        assertFalse(VentJet.debit(VentJet.TAP, () -> 50, amount -> {}));
    }

    @Test
    public void missedPulseMovementOrLosingRankEndsTheBrace() {
        var jet = new VentJet(VisibilityShape.vent(OPERATOR, Vec3.ZERO, END, 3, 20), 0);
        assertEquals(VentJet.Step.STOP, jet.step(21, Vec3.ZERO, 3));
        assertEquals(VentJet.Step.STOP, jet.step(20, new Vec3(1.01, 0, 0), 3));
        assertEquals(VentJet.Step.STOP, jet.step(20, Vec3.ZERO, 2));
        assertEquals(VentJet.Step.STOP, jet.step(1, Vec3.ZERO, 0));
    }

    @Test
    public void onlyHigherRanksSweepInsideItemsAndIncomingArrows() {
        var inside = new Vec3(5, 0, -0.5);
        var incoming = new Vec3(-2, 0, 0);
        for (int rank = 1; rank <= 3; rank++) {
            var lane = VisibilityShape.vent(OPERATOR, Vec3.ZERO, END, rank, 20);
            var item = VentJet.sweep(lane, inside, Vec3.ZERO, false);
            var arrow = VentJet.sweep(lane, END.add(1, 0, 0), incoming, true);
            assertEquals(rank >= 2, item != null && item.z < 0 && item.y > 0);
            assertEquals(rank >= 2, arrow != null && arrow.x == 0 && arrow.z > 0);
            assertNull(VentJet.sweep(lane, inside, incoming.reverse(), true));
            assertNull(VentJet.sweep(lane, inside, Vec3.ZERO, true));
            assertNull(VentJet.sweep(lane, inside.add(0, 0, 3), incoming, true));
            assertNull(VentJet.sweep(lane, END.add(1, 0, 0), Vec3.ZERO, false));
        }
    }
}
