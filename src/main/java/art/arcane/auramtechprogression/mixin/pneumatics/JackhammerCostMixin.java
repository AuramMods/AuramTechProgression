package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsAdaptations;
import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsEquipment;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.desht.pneumaticcraft.api.tileentity.IAirHandlerItem;
import me.desht.pneumaticcraft.common.item.JackHammerItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = JackHammerItem.class, remap = false)
abstract class JackhammerCostMixin {
    @WrapOperation(method = "lambda$onBlockStartBreak$1", at = @At(value = "INVOKE",
            target = "Lme/desht/pneumaticcraft/api/tileentity/IAirHandlerItem;addAir(I)V"))
    private void auram$pay(IAirHandlerItem handler, int change, Operation<Void> original,
                          @Local(argsOnly = true, ordinal = 0) Player actor, @Local(argsOnly = true) BlockPos pos) {
        int before = handler.getAir();
        original.call(handler, PneumaticsEquipment.drain(actor, PneumaticsAdaptations.Perk.DRILL, change));
        PneumaticsEquipment.drillPaid(actor, pos, before, handler.getAir());
    }
}
