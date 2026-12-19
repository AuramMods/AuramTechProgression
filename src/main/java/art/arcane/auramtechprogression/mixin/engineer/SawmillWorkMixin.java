package art.arcane.auramtechprogression.mixin.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerProgress;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockLevel;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.sawmill.SawmillLogic;
import blusunrize.immersiveengineering.common.util.DroppingMultiblockOutput;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SawmillLogic.class, remap = false)
abstract class SawmillWorkMixin {
    @WrapOperation(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/common/util/DroppingMultiblockOutput;insertOrDrop(Lnet/minecraft/world/item/ItemStack;Lblusunrize/immersiveengineering/api/multiblocks/blocks/env/IMultiblockLevel;)V",
            ordinal = 0))
    private void auram$recordMainOutput(DroppingMultiblockOutput port, ItemStack result, IMultiblockLevel level,
                                        Operation<Void> vanilla) {
        vanilla.call(port, result, level);
        if (!result.isEmpty()) {
            var machine = EngineerProgress.master(level);
            var owner = EngineerProgress.owner(machine);
            if (owner != null) EngineerProgress.work(owner, "work/" + EngineerProgress.machineName(machine), 16, "heavy_work", 2, 18);
        }
    }
}
