package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import com.buuz135.industrial.block.resourceproduction.tile.OreLaserBaseTile;
import com.hrznstudio.titanium.component.inventory.SidedInventoryComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = OreLaserBaseTile.class, remap = false)
public interface LaserAccess {
    @Accessor("lens") SidedInventoryComponent<OreLaserBaseTile> auram$lenses();
    @Accessor("output") SidedInventoryComponent<OreLaserBaseTile> auram$output();
    @Accessor("miningDepth") int auram$depth();
}
