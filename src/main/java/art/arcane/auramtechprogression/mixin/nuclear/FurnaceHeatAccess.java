package art.arcane.auramtechprogression.mixin.nuclear;

import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractFurnaceBlockEntity.class)
public interface FurnaceHeatAccess {
    @Accessor("dataAccess")
    ContainerData auram$heat();
}
