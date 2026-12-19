package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.items.equipment.ModularBow;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ModularBow.class, remap = false)
abstract class BowWorkMixin {
    @ModifyExpressionValue(method = {"use", "m_7203_"}, at = @At(value = "INVOKE",
            target = "Lcom/brandon3055/draconicevolution/items/equipment/ModularBow;calculateShotEnergy(Lnet/minecraft/world/item/ItemStack;)J"))
    private long auram$nockCost(long cost, Level level, Player player, InteractionHand hand) {
        return DraconicAdaptations.reduced(cost, DraconicAdaptations.benefit(player, DraconicAdaptations.Perk.BOW));
    }

    @ModifyVariable(method = {"releaseUsing", "m_5551_"}, at = @At(value = "STORE"), ordinal = 0)
    private long auram$drawCost(long cost, ItemStack stack, Level level, LivingEntity shooter, int timeLeft) {
        return DraconicAdaptations.reduced(cost, DraconicAdaptations.benefit(shooter, DraconicAdaptations.Perk.BOW));
    }

    @WrapOperation(method = {"releaseUsing", "m_5551_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", remap = true))
    private boolean auram$arrowLaunched(Level level, Entity arrow, Operation<Boolean> original,
                                       ItemStack stack, Level argument, LivingEntity shooter, int timeLeft) {
        boolean launched = original.call(level, arrow);
        if (launched) DraconicProgress.repeat(shooter, "tool/bow", 14, 2, 60);
        return launched;
    }
}
