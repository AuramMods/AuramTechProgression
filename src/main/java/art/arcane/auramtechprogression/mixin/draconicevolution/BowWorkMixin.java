package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicField;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.items.equipment.ModularBow;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ModularBow.class, remap = false)
abstract class BowWorkMixin {
    @WrapOperation(method = {"releaseUsing", "m_5551_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", remap = true))
    private boolean auram$arrowLaunched(Level level, Entity arrow, Operation<Boolean> original,
                                       ItemStack stack, Level argument, LivingEntity shooter, int timeLeft) {
        boolean launched = original.call(level, arrow);
        if (launched) DraconicProgress.repeat(shooter, "tool/bow", 14, 2, 60);
        if (launched && shooter instanceof ServerPlayer player && arrow instanceof AbstractArrow shot) {
            DraconicField.shot(player, shot);
        }
        return launched;
    }
}
