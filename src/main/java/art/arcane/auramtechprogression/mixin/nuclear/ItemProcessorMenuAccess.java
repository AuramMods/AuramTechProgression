package art.arcane.auramtechprogression.mixin.nuclear;

import nc.processor.ItemProcessorMenu;
import nc.processor.ItemProcessorBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ItemProcessorMenu.class, remap = false)
public interface ItemProcessorMenuAccess {
    @Accessor("processor") ItemProcessorBlockEntity auram$processor();
}
