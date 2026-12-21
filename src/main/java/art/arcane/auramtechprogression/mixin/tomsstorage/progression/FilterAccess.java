package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import com.tom.storagemod.util.FilteredInventoryHandler;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = FilteredInventoryHandler.class, remap = false)
public interface FilterAccess {
    @Accessor("parent") IItemHandler auram$parent();
}
