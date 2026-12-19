package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations;
import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.agriculturehusbandry.tile.HydroponicBedTile;
import com.buuz135.industrial.block.tile.IndustrialWorkingTile;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraftforge.common.IPlantable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = HydroponicBedTile.class, remap = false)
abstract class IrrigationWorkMixin {
    @WrapMethod(method = "work")
    private IndustrialWorkingTile<?>.WorkAction auram$workedCrop(Operation<IndustrialWorkingTile<?>.WorkAction> original) {
        var tile = (HydroponicBedTile) (Object) this;
        var level = tile.getLevel();
        if (level == null || level.isClientSide) return original.call();
        var pos = tile.getBlockPos().above();
        var before = level.getBlockState(pos);
        var result = original.call();
        if (result.getEnergyConsumed() > 0 && (before.getBlock() instanceof BonemealableBlock
                || before.getBlock() instanceof IPlantable || before != level.getBlockState(pos))) {
            IndustrialistProgress.work(tile, "farm/hydroponic", 16, 2, 32);
        }
        return result;
    }

    @ModifyArg(method = "work", at = @At(value = "INVOKE",
            target = "Lcom/hrznstudio/titanium/component/fluid/SidedFluidTankComponent;drainForced(ILnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;"), index = 0)
    private int auram$irrigationCharge(int amount) {
        return IndustrialistAdaptations.irrigation((HydroponicBedTile) (Object) this, amount);
    }
}
