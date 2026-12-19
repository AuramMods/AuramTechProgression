package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "cofh.thermal.core.common.block.entity.device.DeviceTreeExtractorBlockEntity", remap = false)
abstract class TreeExtractorMixin {
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lcofh/lib/common/fluid/FluidStorageCoFH;fill(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)I"))
    private int auram$extracted(int accepted) {
        if (accepted > 0) ThermodynamicsProgress.work(ThermodynamicsProgress.operator((BlockEntity) (Object) this),
                "device/tree_extraction", ThermodynamicsProgress.Activity.EXTRACTION);
        return accepted;
    }
}
