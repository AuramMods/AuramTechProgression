package art.arcane.auramtechprogression.mixin.nuclear;

import nc.processor.FluidProcessorMenu;
import nc.processor.FluidProcessorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = FluidProcessorMenu.class, remap = false)
public interface FluidProcessorMenuAccess {
    @Accessor("machine") FluidProcessorBlockEntity auram$machine();
}
