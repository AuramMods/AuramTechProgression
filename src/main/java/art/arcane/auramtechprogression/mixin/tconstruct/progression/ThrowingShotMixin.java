package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import slimeknights.tconstruct.tools.modules.interaction.ThrowingModule;

@Mixin(value = ThrowingModule.class, remap = false)
abstract class ThrowingShotMixin {
    @WrapOperation(method = "onStoppedUsing",
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean auram$throwTool(Level level, Entity entity, Operation<Boolean> original,
                                    @Local(argsOnly = true) LivingEntity thrower) {
        boolean launched = original.call(level, entity);
        if (launched && entity instanceof Projectile shot) ForgingProgress.shot(thrower, shot);
        return launched;
    }
}
