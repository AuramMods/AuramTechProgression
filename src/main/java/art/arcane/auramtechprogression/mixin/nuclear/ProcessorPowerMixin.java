package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearWorkshop;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;

@Mixin(targets = "nc.processor.UpgradableProcessorBlockEntity", remap = false)
abstract class ProcessorPowerMixin {
    @Shadow @Final private boolean generator;

    @WrapMethod(method = "payForProcessingTick")
    private boolean auram$paid(double work, Operation<Boolean> original) {
        boolean paid = original.call(work);
        if (paid && !generator) NuclearWorkshop.paid((BlockEntity) (Object) this);
        return paid;
    }
}
