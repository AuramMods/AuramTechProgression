package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.item.MobImprisonmentToolItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

@Mixin(value = MobImprisonmentToolItem.class, remap = false)
abstract class ImprisonmentWorkMixin {
    @Inject(method = "interactLivingEntity", remap = true, at = @At("RETURN"))
    private void auram$capturedCreature(ItemStack stack, Player player, LivingEntity target, InteractionHand hand,
                                        CallbackInfoReturnable<InteractionResult> result) {
        if (result.getReturnValue().consumesAction() && target.isRemoved()) {
            IndustrialistProgress.tool(player, "tools/capture", 14);
            if (target instanceof net.minecraft.world.entity.animal.Animal animal && player instanceof net.minecraft.server.level.ServerPlayer actor) {
                if (!IndustrialistProgress.has(actor, "tools/rescue_animal")) IndustrialistProgress.tool(actor, "tools/rescue_animal", 8);
                art.arcane.auramtechprogression.compat.industrialforegoing.progression.RescueCapsule.captured(actor, animal, hand, stack);
            }
        }
    }

    @WrapOperation(method = "release", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean auram$releasedCreature(Level level, Entity creature, Operation<Boolean> original,
                                           @Local(argsOnly = true) Player player) {
        boolean accepted = original.call(level, creature);
        if (accepted) IndustrialistProgress.tool(player, "tools/release", 16);
        return accepted;
    }
}
