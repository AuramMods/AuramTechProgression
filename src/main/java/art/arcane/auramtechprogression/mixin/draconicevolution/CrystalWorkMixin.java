package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.blocks.energynet.tileentity.TileCrystalBase;
import com.brandon3055.draconicevolution.blocks.energynet.tileentity.TileCrystalWirelessIO;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TileCrystalBase.class, remap = false)
abstract class CrystalWorkMixin {
    @WrapMethod(method = "binderUsed")
    private boolean auram$successfulLink(Player player, BlockPos target, Direction side, Operation<Boolean> original) {
        TileCrystalBase crystal = (TileCrystalBase) (Object) this;
        boolean newLink = player instanceof ServerPlayer && !crystal.getLinks().contains(target);
        boolean result = original.call(player, target, side);
        if (newLink && result && crystal.getLinks().contains(target)) {
            DraconicProgress.repeat(player, "energy/link", 14, 2, 26);
            if (crystal instanceof TileCrystalWirelessIO || crystal.getLevel().getBlockEntity(target) instanceof TileCrystalWirelessIO) {
                DraconicProgress.work(player, "energy/wireless_link", 16);
            }
        }
        return result;
    }
}
