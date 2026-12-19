package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mrtjp.projectred.fabrication.editor.EditorDataUtils;
import mrtjp.projectred.fabrication.tile.ICWorkbenchBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ICWorkbenchBlockEntity.class, remap = false)
abstract class ICWorkbenchMixin {
    @WrapOperation(method = "onBlockActivated", at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/fabrication/tile/ICWorkbenchBlockEntity;dropBlueprintStack(Lnet/minecraft/world/item/ItemStack;)V"), require = 1)
    private void auram$inspectBlueprint(ICWorkbenchBlockEntity bench, ItemStack output, Operation<Void> original,
                                       Player actor, InteractionHand hand, BlockHitResult hit) {
        original.call(bench, output);
        if (actor instanceof ServerPlayer player && EditorDataUtils.canFabricate(output.getTag())) {
            ElectricianProgress.work(player, "ic/compiled", 23, "design", 0, 0);
        }
    }
}
