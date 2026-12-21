package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraftforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = MillstoneBlockEntity.class, remap = false)
abstract class MillstoneWorkMixin {
    @WrapMethod(method = "process")
    private void auram$receivedMilledStock(Operation<Void> original) {
        var tile = (MillstoneBlockEntity) (Object) this;
        var owner = CreationistProgress.owner(tile);
        int before = owner == null ? 0 : count(tile.outputInv);
        original.call();
        if (owner != null && count(tile.outputInv) > before) {
            CreationistProgress.work(owner, "work/mill", 15, 2, 32);
        }
    }

    private static int count(ItemStackHandler output) {
        int count = 0;
        for (int slot = 0; slot < output.getSlots(); slot++) count += output.getStackInSlot(slot).getCount();
        return count;
    }
}
