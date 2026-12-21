package art.arcane.auramtechprogression;

import art.arcane.auramtechprogression.contributors.TechFamilies;
import art.arcane.auramtechprogression.contributors.TechLegacyProofs;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

@Mod(AuramTechProgression.MOD_ID)
public final class AuramTechProgression {
    public static final String MOD_ID = "auramtechprogression";

    public AuramTechProgression() {
        if (ModList.get().isLoaded("adapt")) {
            TechFamilies.contribute();
            TechLegacyProofs.register();
        }
    }
}
