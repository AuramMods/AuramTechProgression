package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MechanicalPressBlockEntity.class, remap = false)
abstract class PressWorkMixin {
    @Inject(method = "onItemPressed", at = @At("TAIL"))
    private void auram$pressedItem(ItemStack result, CallbackInfo ci) {
        if (result.isEmpty()) return;
        var tile = (MechanicalPressBlockEntity) (Object) this;
        CreationistProgress.work(tile, "work/press", 15, 2, 36);
        if (BuiltInRegistries.ITEM.getKey(result.getItem()).toString().equals("create:track")) {
            CreationistProgress.work(tile, "rail/track", 19, 0, 0);
        }
    }
}
