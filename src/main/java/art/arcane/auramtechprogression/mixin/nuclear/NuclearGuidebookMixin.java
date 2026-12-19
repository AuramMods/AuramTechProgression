package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import nc.compat.patchouli.Guidebook;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = Guidebook.class, remap = false)
abstract class NuclearGuidebookMixin {
    @WrapMethod(method = "give")
    private static void auram$observeGift(ServerPlayer player, Operation<Void> original) {
        boolean heldBefore = NuclearProgress.isGuide(player.getMainHandItem());
        original.call(player);
        if (!heldBefore && NuclearProgress.isGuide(player.getMainHandItem())) {
            NuclearProgress.issuedGuideToHand(player);
        }
    }
}
