package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.api.modules.data.EnergyLinkData;
import com.brandon3055.draconicevolution.api.modules.entities.EnergyLinkEntity;
import com.brandon3055.draconicevolution.api.modules.lib.ModuleContext;
import com.brandon3055.draconicevolution.api.modules.lib.StackModuleContext;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = EnergyLinkEntity.class, remap = false)
abstract class EnergyLinkWorkMixin {
    @ModifyArg(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/brandon3055/draconicevolution/api/modules/entities/EnergyLinkEntity;updateConnection(Lcom/brandon3055/draconicevolution/api/modules/data/EnergyLinkData;Lcom/brandon3055/brandonscore/api/power/IOPStorage;Lcom/brandon3055/draconicevolution/blocks/tileentity/TileEnergyCore;)Z"), index = 0)
    private EnergyLinkData auram$lowerLoss(EnergyLinkData nativeData, @Local StackModuleContext context) {
        int rank = DraconicAdaptations.benefit(context.getEntity(), DraconicAdaptations.Perk.LINK);
        if (rank == 0) return nativeData;
        long maintenance = DraconicAdaptations.reduced(nativeData.operationEnergy(), rank);
        return new EnergyLinkData(nativeData.activationEnergy(), maintenance, nativeData.transferLimit(), nativeData.xDimensional());
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcodechicken/lib/math/MathHelper;approachExp(DDD)D"))
    private double auram$linkDelivered(double current, double inserted, double ratio, Operation<Double> original,
                                       ModuleContext argument, @Local StackModuleContext context) {
        if (inserted > 0 && context.getEntity() instanceof ServerPlayer player
                && !DraconicProgress.has(player, "energy/link_charge")) {
            DraconicProgress.work(player, "energy/link_charge", 22);
        }
        return original.call(current, inserted, ratio);
    }
}
