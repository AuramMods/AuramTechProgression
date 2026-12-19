package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations;
import com.buuz135.industrial.block.core.tile.LatexProcessingUnitTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = LatexProcessingUnitTile.class, remap = false)
abstract class LatexWorkMixin {
    @ModifyArg(method = "lambda$onFinish$2", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/hrznstudio/titanium/component/fluid/SidedFluidTankComponent;drain(ILnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;"), index = 0)
    private int auram$latexCharge(int amount) {
        return IndustrialistAdaptations.latexCharge((LatexProcessingUnitTile) (Object) this, amount);
    }
}
