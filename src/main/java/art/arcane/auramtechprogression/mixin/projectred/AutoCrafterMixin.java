package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianWorkshop;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mrtjp.projectred.expansion.CraftingHelper;
import mrtjp.projectred.expansion.tile.AutoCrafterBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AutoCrafterBlockEntity.class, remap = false)
abstract class AutoCrafterMixin {
    @WrapOperation(method = "finishWork", at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/expansion/CraftingHelper;onCraftedIntoStorage()Z"), require = 1)
    private boolean auram$recordCraft(CraftingHelper helper, Operation<Boolean> original) {
        boolean crafted = original.call(helper);
        if (crafted) ElectricianWorkshop.commissioned((AutoCrafterBlockEntity) (Object) this, "workshop/auto_craft");
        return crafted;
    }
}
