package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.ObeliskFront;
import com.enderio.enderio.content.machines.obelisks.weather.WeatherChangeRecipe;
import com.enderio.enderio.content.machines.obelisks.weather.WeatherObeliskBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WeatherObeliskBlockEntity.class, remap = false)
abstract class WeatherFrontMixin {
    @Inject(method = "applyWeather", at = @At("HEAD"), cancellable = true)
    private void auram$local(ServerLevel level, WeatherChangeRecipe.WeatherMode mode, CallbackInfo ci) {
        var machine = (BlockEntity) (Object) this;
        if (ObeliskFront.local(machine)) {
            ObeliskFront.clearTarget(machine);
            ci.cancel();
        }
    }
}
