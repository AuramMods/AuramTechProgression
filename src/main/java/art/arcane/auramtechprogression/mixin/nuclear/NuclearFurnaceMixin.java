package art.arcane.auramtechprogression.mixin.nuclear;

import art.arcane.auramtechprogression.compat.nuclear.NuclearWorkshop;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import nc.processor.NuclearFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = NuclearFurnaceBlockEntity.class, remap = false)
abstract class NuclearFurnaceMixin {
    @ModifyExpressionValue(method = "tick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V", at = {
            @At(value = "INVOKE", target = "Lnc/processor/NuclearFurnaceBlockEntity;getBurnDuration(Lnet/minecraft/world/item/ItemStack;)I"),
            @At(value = "INVOKE", target = "Lnc/processor/NuclearFurnaceBlockEntity;m_7743_(Lnet/minecraft/world/item/ItemStack;)I")
    })
    private int auram$burnDuration(int duration) {
        return NuclearWorkshop.startBurn((NuclearFurnaceBlockEntity) (Object) this, duration);
    }

    @Inject(method = "finishSmelting", at = @At("RETURN"))
    private void auram$finished(CallbackInfo callback) {
        NuclearWorkshop.completed((NuclearFurnaceBlockEntity) (Object) this, "shop/furnace", 14, "furnace", 20);
    }
}
