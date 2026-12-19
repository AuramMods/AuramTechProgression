package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianMenu;
import mrtjp.projectred.fabrication.inventory.container.FabricationMachineMenu;
import mrtjp.projectred.fabrication.tile.FabricationMachineBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = FabricationMachineMenu.class, remap = false)
abstract class FabricationMenuMixin implements ElectricianMenu {
    @Shadow @Final private FabricationMachineBlockEntity tile;

    @Override
    public BlockEntity auram$workshopTile() {
        return tile;
    }
}
