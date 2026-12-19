package art.arcane.auramtechprogression.contributors;

import art.arcane.auramprogression.api.Families;
import art.arcane.auramprogression.api.Family;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TechFamiliesTest {
    @Test
    public void contributesInOriginalOrderWithoutLoadingAbsentTargets() {
        TechFamilies.contribute();
        var selection = Families.activate("enderio"::equals);
        assertEquals(List.of(
                "auram:enderneering",
                "auram:mekanist",
                "auram:forging",
                "auram:accounting",
                "auram:industrialist",
                "auram:creationist",
                "auram:draconic",
                "auram:electrician",
                "auram:psionic",
                "auram:integrator",
                "auram:pneumatics",
                "auram:nuclear",
                "auram:storagous",
                "auram:networking",
                "auram:engineer",
                "auram:quantum",
                "auram:equivalence",
                "auram:optimization",
                "auram:extremism",
                "auram:thermodynamics"), selection.all().stream().map(Family::id).toList());
        assertTrue(selection.all().stream().allMatch(family -> family.owner() == TechFamilies.class));
        assertEquals(List.of("auram:enderneering"), selection.enabled().stream().map(Family::id).toList());
    }
}
