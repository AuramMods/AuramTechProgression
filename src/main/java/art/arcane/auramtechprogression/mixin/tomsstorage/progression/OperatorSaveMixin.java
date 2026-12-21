package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import com.tom.storagemod.tile.BasicInventoryHopperBlockEntity;
import com.tom.storagemod.tile.LevelEmitterBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {BasicInventoryHopperBlockEntity.class, LevelEmitterBlockEntity.class}, remap = false)
abstract class OperatorSaveMixin {
    @Inject(method = "saveAdditional", at = @At("TAIL"), remap = true)
    private void auram$saveOperator(CompoundTag tag, CallbackInfo callback) {
        var data = ((BlockEntity) (Object) this).getPersistentData();
        if (!data.isEmpty()) tag.put("ForgeData", data.copy());
    }
}
