package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.draconicevolution.blocks.tileentity.TileEnergyPylon;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TileEnergyPylon.class, remap = false)
abstract class PylonWorkMixin {
    @Inject(method = "handleRemoteClick", at = @At("RETURN"))
    private void auram$pylonToggled(Player actor, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (!(actor instanceof ServerPlayer player)) return;
        TileEnergyPylon pylon = (TileEnergyPylon) (Object) this;
        if (!pylon.structureValid.get() || pylon.getCore() == null || !pylon.getCore().active.get()) return;
        DraconicProgress.work(player, pylon.ioMode.get().canReceive() ? "energy/pylon_input" : "energy/pylon_output", 10);
    }
}
