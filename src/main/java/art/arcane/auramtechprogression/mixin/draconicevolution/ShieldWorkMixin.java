package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicField;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.api.modules.entities.ShieldControlEntity;
import com.brandon3055.draconicevolution.api.modules.lib.ModuleContext;
import com.brandon3055.draconicevolution.api.modules.lib.StackModuleContext;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingEvent;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShieldControlEntity.class, remap = false)
abstract class ShieldWorkMixin {
    @Shadow private double shieldPoints;
    @Shadow private long lastHitTime;
    @Unique private long auram$recordedRecovery;

    @Inject(method = "tick", at = @At("HEAD"))
    private void auram$beforeCharge(ModuleContext context, CallbackInfo ci, @Share("before") LocalDoubleRef before) {
        before.set(shieldPoints);
    }

    @Inject(method = "tryBlockDamage", at = @At("HEAD"))
    private void auram$beforeHit(@Coerce LivingEvent event, CallbackInfo ci, @Share("points") LocalDoubleRef points) {
        points.set(((ShieldControlEntity) (Object) this).getShieldPoints());
    }

    @Inject(method = "tryBlockDamage", at = @At("RETURN"))
    private void auram$afterHit(@Coerce LivingEvent event, CallbackInfo ci, @Share("points") LocalDoubleRef points) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DraconicField.blocked(player, points.get() - ((ShieldControlEntity) (Object) this).getShieldPoints());
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void auram$afterCharge(ModuleContext context, CallbackInfo ci, @Share("before") LocalDoubleRef before) {
        if (shieldPoints <= before.get() || lastHitTime == 0 || lastHitTime == auram$recordedRecovery
                || !(context instanceof StackModuleContext stack) || !stack.isEquipped()) return;
        auram$recordedRecovery = lastHitTime;
        DraconicProgress.repeat(stack.getEntity(), "tool/shield", 16, 2, 36);
    }
}
