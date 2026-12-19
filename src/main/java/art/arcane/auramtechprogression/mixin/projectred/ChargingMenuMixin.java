package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianMenu;
import mrtjp.projectred.expansion.inventory.container.ChargingBenchMenu;
import mrtjp.projectred.expansion.tile.ChargingBenchBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ChargingBenchMenu.class, remap = false)
abstract class ChargingMenuMixin implements ElectricianMenu {
    @Shadow @Final private ChargingBenchBlockEntity tile;

    @Override
    public BlockEntity auram$workshopTile() {
        return tile;
    }
}
