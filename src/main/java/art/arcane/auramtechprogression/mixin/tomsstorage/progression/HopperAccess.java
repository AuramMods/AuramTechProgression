package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import com.tom.storagemod.tile.AbstractInventoryHopperBlockEntity;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AbstractInventoryHopperBlockEntity.class, remap = false)
public interface HopperAccess {
    @Accessor("top") LazyOptional<IItemHandler> auram$input();
    @Accessor("bottom") LazyOptional<IItemHandler> auram$output();
}
