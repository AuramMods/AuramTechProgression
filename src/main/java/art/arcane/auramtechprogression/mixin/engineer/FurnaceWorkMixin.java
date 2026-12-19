package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.FurnaceHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FurnaceHandler.class, remap = false)
abstract class FurnaceWorkMixin {
    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/common/blocks/multiblocks/logic/FurnaceHandler;doRecipeIO(Lblusunrize/immersiveengineering/common/blocks/multiblocks/logic/FurnaceHandler$IFurnaceEnvironment;)V"))
    private void auram$recordSteelOrAlloy(FurnaceHandler<?> furnace, FurnaceHandler.IFurnaceEnvironment<?> inventory,
                                         Operation<Void> vanilla, @Local(argsOnly = true) IMultiblockContext<?> context) {
        // The exact native blast furnaces and kiln consume their primary input in slot zero.
        int before = inventory.getInventory().getStackInSlot(0).getCount();
        vanilla.call(furnace, inventory);
        if (inventory.getInventory().getStackInSlot(0).getCount() < before) {
            var master = EngineerProgress.master(context.getLevel());
            var owner = EngineerProgress.owner(master);
            if (owner != null) EngineerProgress.work(owner, "work/" + EngineerProgress.machineName(master), 13, "furnace", 2, 18);
        }
    }
}
