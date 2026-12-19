package art.arcane.auramtechprogression.mixin.pneumatics;

import art.arcane.auramtechprogression.compat.pneumatics.PneumaticsWorkshop;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import me.desht.pneumaticcraft.common.event.MiscEventHandler;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.level.ExplosionEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MiscEventHandler.class, remap = false)
abstract class ExplosionCraftMixin {
    @WrapOperation(method = "explosionCraftingEvent", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/entity/item/ItemEntity;setItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void auram$compressed(ItemEntity item, ItemStack result, Operation<Void> original,
                                  @Local(argsOnly = true) ExplosionEvent.Detonate event) {
        var actor = event.getExplosion().getIndirectSourceEntity();
        var input = item.getItem();
        original.call(item, result);
        if (ItemStack.matches(result, item.getItem())) PneumaticsWorkshop.compressed(item, actor, input, result);
    }
}
