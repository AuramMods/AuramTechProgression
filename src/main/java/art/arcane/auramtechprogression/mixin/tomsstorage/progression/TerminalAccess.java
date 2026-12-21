package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import com.tom.storagemod.tile.StorageTerminalBlockEntity;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = StorageTerminalBlockEntity.class, remap = false)
public interface TerminalAccess {
    @Accessor("itemHandler") IItemHandler auram$storage();
}
