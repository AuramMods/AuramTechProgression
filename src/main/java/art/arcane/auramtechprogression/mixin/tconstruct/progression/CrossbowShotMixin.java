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
import slimeknights.tconstruct.library.tools.item.ranged.ModifiableCrossbowItem;

@Mixin(value = ModifiableCrossbowItem.class, remap = false)
abstract class CrossbowShotMixin {
    @WrapOperation(method = "fireCrossbow(Lslimeknights/tconstruct/library/tools/nbt/IToolStackView;Lnet/minecraft/world/entity/LivingEntity;ZLnet/minecraft/world/InteractionHand;Lnet/minecraft/nbt/CompoundTag;)V",
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean auram$crossbowShot(Level level, Entity entity, Operation<Boolean> original,
                                             @Local(argsOnly = true) LivingEntity shooter) {
        boolean launched = original.call(level, entity);
        if (launched && entity instanceof Projectile shot) ForgingProgress.shot(shooter, shot);
        return launched;
    }
}
