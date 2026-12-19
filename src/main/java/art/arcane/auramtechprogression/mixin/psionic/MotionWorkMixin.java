package art.arcane.auramtechprogression.mixin.psionic;

import art.arcane.auramtechprogression.compat.psionic.PsionicSpells;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vazkii.psi.api.spell.SpellContext;
import vazkii.psi.common.spell.trick.entity.PieceTrickAddMotion;

@Mixin(value = PieceTrickAddMotion.class, remap = false)
abstract class MotionWorkMixin {
    @WrapOperation(method = "addMotion", at = @At(value = "INVOKE",
            target = "Lvazkii/psi/common/core/handler/AdditiveMotionHandler;addMotion(Lnet/minecraft/world/entity/Entity;DDD)V"), require = 1)
    private static void auram$appliedMotion(Entity entity, double x, double y, double z, Operation<Void> original,
                                           SpellContext context) {
        original.call(entity, x, y, z);
        if (x * x + y * y + z * z > 1.0E-8) PsionicSpells.completed(context, "exercise/motion", 13, true);
    }
}
