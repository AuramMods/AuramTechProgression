package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.ReactorTrial;
import nc.multiblock.fission.FissionMaterials;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.Set;

@Mixin(targets = "nc.multiblock.fission.SolidFissionCore", remap = false)
abstract class FissionTraceMixin {
    @Inject(method = "recordModerators", at = @At("HEAD"))
    private static void auram$line(ServerLevel level, FissionMaterials materials, @Coerce Object line,
                                   Set<?> parts, Set<?> active, Map<?, ?> flux, CallbackInfo info) {
        ReactorTrial.trace(level, line);
    }
}
