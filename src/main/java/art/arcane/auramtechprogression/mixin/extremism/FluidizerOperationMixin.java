package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import art.arcane.auramtechprogression.compat.extremereactors.CoolantReserve;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.zerono.mods.extremereactors.gamecontent.multiblock.fluidizer.MultiblockFluidizer;
import it.zerono.mods.extremereactors.gamecontent.multiblock.fluidizer.recipe.IFluidizerRecipe;
import it.zerono.mods.zerocore.lib.fluid.FluidTank;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MultiblockFluidizer.class, remap = false)
public abstract class FluidizerOperationMixin {
    @Shadow @Final private FluidTank _outputTank;
    @Unique private IFluidHandler auram$output;

    @ModifyReturnValue(method = "getFluidHandler", at = @At("RETURN"))
    private IFluidHandler auram$reserve(IFluidHandler original) {
        if (auram$output == null) auram$output = CoolantReserve.protect((MultiblockFluidizer) (Object) this, original, _outputTank);
        return auram$output;
    }

    @ModifyExpressionValue(method = "canProcessRecipe", at = @At(value = "INVOKE",
            target = "Ljava/lang/Integer;intValue()I"))
    private int auram$requiredFee(int base, IFluidizerRecipe recipe) {
        long required = (long) base * recipe.getEnergyUsageMultiplier();
        return (int) Math.min(Integer.MAX_VALUE, required);
    }

    @WrapMethod(method = "updateServer")
    private boolean auram$observeResult(Operation<Boolean> original) {
        var player = ExtremismProgress.operator(this);
        if (player == null) return original.call();
        var machine = (MultiblockFluidizer) (Object) this;
        int before = _outputTank.getFluidAmount();
        boolean changed = original.call();
        if (_outputTank.getFluidAmount() > before) {
            CoolantReserve.produced(machine, _outputTank, _outputTank.getFluidAmount() - before);
            var key = BuiltInRegistries.FLUID.getKey(_outputTank.getFluid().getFluid());
            var type = machine.getRecipeType();
            switch (type) {
                case Solid -> ExtremismProgress.machineWork(player, "fluidizer/solid", 18, "liquefying", 0, 0);
                case SolidMixing -> ExtremismProgress.machineWork(player, "fluidizer/solid_mix", 20, "mixing", 0, 0);
                case FluidMixing -> ExtremismProgress.machineWork(player, "fluidizer/fluid_mix", 22, "mixing", 0, 0);
                default -> { }
            }
            if (type == IFluidizerRecipe.Type.SolidMixing || type == IFluidizerRecipe.Type.FluidMixing)
                ExtremismProgress.machineWork(player, "fluidizer/mixing", 12, "first_mix", 0, 0);
            if (ExtremismProgress.MOD.equals(key.getNamespace())) {
                ExtremismProgress.machineWork(player, "fluidizer/" + key.getPath(), 12, "fluidizing", 2, 22);
                if ("verderium".equals(key.getPath()) && type == IFluidizerRecipe.Type.FluidMixing)
                    ExtremismProgress.machineWork(player, "fluidizer/fluid_mix_verderium", 9, "alternate_mix", 0, 0);
                if ("verderium".equals(key.getPath()) && type == IFluidizerRecipe.Type.SolidMixing)
                    ExtremismProgress.machineWork(player, "fluidizer/solid_mix_verderium", 9, "alternate_mix", 0, 0);
            }
        }
        return changed;
    }
}
