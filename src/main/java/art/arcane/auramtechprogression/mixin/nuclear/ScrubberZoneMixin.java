package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.CleanRoom;
import com.llamalad7.mixinextras.sugar.Local;
import nc.processor.RadiationScrubber;
import nc.radiation.WorldRadiation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

@Mixin(value = WorldRadiation.class, remap = false)
abstract class ScrubberZoneMixin {
    @Inject(method = "sample", at = @At(value = "INVOKE", target = "Ljava/util/ArrayList;isEmpty()Z"))
    private static void auram$zone(CallbackInfo callback, @Local(argsOnly = true) ServerLevel level,
                                   @Local(argsOnly = true) LevelChunk chunk, @Local ArrayList<RadiationScrubber> machines) {
        CleanRoom.route(level, chunk.getPos(), machines);
    }
}
