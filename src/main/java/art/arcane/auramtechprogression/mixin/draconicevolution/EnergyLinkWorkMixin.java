package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicField;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.api.modules.entities.EnergyLinkEntity;
import com.brandon3055.draconicevolution.api.modules.lib.ModuleContext;
import com.brandon3055.draconicevolution.api.modules.lib.StackModuleContext;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = EnergyLinkEntity.class, remap = false)
abstract class EnergyLinkWorkMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcodechicken/lib/math/MathHelper;approachExp(DDD)D"))
    private double auram$linkDelivered(double current, double inserted, double ratio, Operation<Double> original,
                                       ModuleContext argument, @Local StackModuleContext context) {
        if (context.getEntity() instanceof ServerPlayer holder && holder.getMainHandItem() == context.getStack()) {
            DraconicField.linked(holder, context.getStack());
        }
        if (inserted > 0 && context.getEntity() instanceof ServerPlayer player
                && !DraconicProgress.has(player, "energy/link_charge")) {
            DraconicProgress.work(player, "energy/link_charge", 22);
        }
        return original.call(current, inserted, ratio);
    }
}
