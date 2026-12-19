package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations;
import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.fluids.spout.SpoutBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SpoutBlockEntity.class, remap = false)
abstract class SpoutWorkMixin {
    @WrapOperation(method = "whenItemHeld", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/fluids/spout/FillingBySpout;fillItem(Lnet/minecraft/world/level/Level;ILnet/minecraft/world/item/ItemStack;Lnet/minecraftforge/fluids/FluidStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$paidFill(Level level, int volume, ItemStack input, FluidStack fluid,
                                    Operation<ItemStack> original) {
        int before = fluid.getAmount();
        ItemStack result = original.call(level, volume, input, fluid);
        int charged = before - fluid.getAmount();
        if (!level.isClientSide && !result.isEmpty() && charged > 0) {
            var tile = (SpoutBlockEntity) (Object) this;
            int refund = CreationistAdaptations.spoutRefund(tile, charged);
            // FluidStack retains the fluid and its tag after shrinking to zero.
            if (refund > 0) fluid.setAmount(before - charged + refund);
            CreationistProgress.work(tile, "fluid/fill", 16, 2, 34);
        }
        return result;
    }
}
