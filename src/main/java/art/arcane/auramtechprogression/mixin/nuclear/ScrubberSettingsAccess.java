package art.arcane.auramtechprogression.mixin.nuclear;

import nc.radiation.ScrubberSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ScrubberSettings.class, remap = false)
public interface ScrubberSettingsAccess {
    @Invoker("nonlinear")
    static boolean auram$nonlinear() { throw new AssertionError(); }

    @Invoker("nonlinearFraction")
    static double auram$fraction(double total) { throw new AssertionError(); }
}
