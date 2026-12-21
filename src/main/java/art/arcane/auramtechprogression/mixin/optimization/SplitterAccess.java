package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.satiscraftory.block.entity.SplitterBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = SplitterBlockEntity.class, remap = false)
public interface SplitterAccess {
    @Accessor("nextOutputIndex") int auram$next();
    @Invoker("matchesOutput") boolean auram$matches(Direction side, ItemStack stack, boolean overflow);
}
