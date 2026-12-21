package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import com.buuz135.industrial.block.generator.tile.BioReactorTile;
import com.hrznstudio.titanium.component.fluid.SidedFluidTankComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = BioReactorTile.class, remap = false)
public interface BiofuelAccess {
    @Accessor("biofuel") SidedFluidTankComponent<BioReactorTile> auram$biofuel();
}
