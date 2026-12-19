package art.arcane.auramtechprogression.mixin.nuclear;

import nc.processor.ScrubberMenu;
import nc.processor.RadiationScrubber;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ScrubberMenu.class, remap = false)
public interface ScrubberMenuAccess {
    @Accessor("scrubber") RadiationScrubber auram$scrubber();
}
