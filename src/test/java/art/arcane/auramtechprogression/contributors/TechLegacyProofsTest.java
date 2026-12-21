package art.arcane.auramtechprogression.contributors;

import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.LegacyProofs;
import net.minecraft.nbt.CompoundTag;
import org.junit.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.*;

public class TechLegacyProofsTest {
    @Test
    public void nuclearUsesOnlyTheSixOriginalReceipts() {
        var expected = Map.of("shop/process", "processor_calibration", "shop/furnace", "sustained_heat",
                "field/shield", "shield_fit", "field/treat", "field_medicine", "field/scrub", "filter_tuning",
                "field/wasteland", "wasteland_surefoot");
        expected.forEach((receipt, slot) -> {
            var data = new CompoundTag();
            var history = new CompoundTag();
            history.putBoolean(receipt, true);
            history.putBoolean("assembly/solid", true);
            history.putBoolean("field/geiger", true);
            data.put("auram.nuclear", history);
            var answers = capture(data, Set.of("nuclearcraft:fission/solid_fission_reactor_assembled"));
            assertEquals(115, answers.size());
            assertTrue(answers.get(Id.parse("auram:nuclear/" + slot)));
            assertEquals(1, answers.values().stream().filter(Boolean::booleanValue).count());
        });
    }

    @Test
    public void combinedAndAlternativeGatesAreNotGenericMilestones() {
        var data = new CompoundTag();
        var reactor = new CompoundTag();
        reactor.putBoolean("reactor/passive", true);
        data.put("auram.extremism", reactor);
        var quantum = new CompoundTag();
        quantum.putBoolean("pair", true);
        data.put("auram.quantum", quantum);
        var advancements = Set.of("integrateddynamics:logic_operations/arithmetic_addition", "pneumaticcraft:flight");
        var before = capture(data, advancements);
        assertTrue(before.get(Id.parse("auram:pneumatics/boot_regulation")));
        assertEquals(1, before.values().stream().filter(Boolean::booleanValue).count());
        reactor.putBoolean("reactor/burn", true);
        quantum.putBoolean("pair/computer", true);
        var integrator = new CompoundTag();
        integrator.putBoolean("part/reader", true);
        data.put("auram.integrator", integrator);
        var after = capture(data, advancements);
        assertTrue(after.get(Id.parse("auram:integrator/circuit_survey")));
        assertTrue(after.get(Id.parse("auram:extremism/metered_fission")));
        assertTrue(after.get(Id.parse("auram:quantum/resonant_pairing")));
    }

    private static Map<Id, Boolean> capture(CompoundTag data, Set<String> advancements) {
        var proofs = new LegacyProofs(UUID.randomUUID(), data, id -> advancements.contains(id.toString()));
        TechLegacyProofs.capture(proofs);
        return proofs.answers();
    }
}
