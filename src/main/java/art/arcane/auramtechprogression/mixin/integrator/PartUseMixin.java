package art.arcane.auramtechprogression.mixin.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorNetwork;
import art.arcane.auramtechprogression.compat.integrator.IntegratorProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.cyclops.integrateddynamics.api.part.IPartType;
import org.cyclops.integrateddynamics.core.item.ItemPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ItemPart.class, remap = false)
abstract class PartUseMixin {
    @WrapOperation(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lorg/cyclops/integrateddynamics/core/helper/PartHelpers;addPart(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lorg/cyclops/integrateddynamics/api/part/IPartType;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean auram$placed(Level level, BlockPos pos, Direction side, IPartType<?, ?> part, ItemStack stack,
                                 Operation<Boolean> original, @Local(argsOnly = true) UseOnContext context) {
        boolean placed = original.call(level, pos, side, part, stack);
        if (placed) IntegratorNetwork.placed(context, IntegratorProgress.itemId(stack).getPath());
        return placed;
    }
}
