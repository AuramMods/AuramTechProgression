package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianProgress;
import codechicken.multipart.util.PartRayTraceResult;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mrtjp.projectred.api.IScrewdriver;
import mrtjp.projectred.integration.part.GatePart;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = GatePart.class, remap = false)
abstract class GateAdjustmentMixin {
    @WrapMethod(method = "activate")
    private InteractionResult auram$adjusted(Player actor, PartRayTraceResult hit, ItemStack stack, InteractionHand hand,
                                             Operation<InteractionResult> original) {
        var gate = (GatePart) (Object) this;
        boolean tool = stack.getItem() instanceof IScrewdriver;
        int orientation = gate.getOrientation();
        int shape = gate.shape();
        var result = original.call(actor, hit, stack, hand);
        if (actor instanceof ServerPlayer player && tool && result.consumesAction()
                && (orientation != gate.getOrientation() || shape != gate.shape())) {
            ElectricianProgress.work(player, "tool/adjusted", 10, "adjustment", 1, 12);
        }
        return result;
    }
}
