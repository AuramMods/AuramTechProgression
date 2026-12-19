package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations;
import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "cofh.thermal.cultivation.common.item.WateringCanItem", remap = false)
abstract class WateringCanMixin {
    // useOn in the installed Forge jar. The second BlockPos is the native watering center.
    @WrapOperation(method = "m_6225_", at = @At(value = "INVOKE",
            target = "Lcofh/thermal/cultivation/common/item/WateringCanItem;drain(Lnet/minecraft/world/item/ItemStack;ILnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack auram$waterPlot(@Coerce Object tool, ItemStack stack, int amount, FluidAction action,
                                       Operation<FluidStack> original, UseOnContext context, @Local(ordinal = 1) BlockPos center,
                                       @Local(ordinal = 0) int radius) {
        if (!(context.getPlayer() instanceof ServerPlayer player)
                || !ThermodynamicsProgress.wateringPlot(context.getLevel(), center, radius))
            return original.call(tool, stack, amount, action);
        int benefit = ThermodynamicsAdaptations.benefit(player, ThermodynamicsAdaptations.Perk.WATER);
        FluidStack paid = original.call(tool, stack, ThermodynamicsProgress.reduce(amount, benefit), action);
        if (!paid.isEmpty()) ThermodynamicsProgress.work(player, "water/crops", ThermodynamicsProgress.Activity.WATERING);
        return paid;
    }
}
