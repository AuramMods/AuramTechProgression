package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import codechicken.lib.data.MCDataInput;
import com.brandon3055.draconicevolution.blocks.tileentity.TileEnergyCore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TileEnergyCore.class, remap = false)
abstract class EnergyCoreWorkMixin {
    @WrapOperation(method = "receivePacketFromClient", at = @At(value = "INVOKE",
            target = "Lcom/brandon3055/draconicevolution/blocks/tileentity/TileEnergyCore;toggleActivation()V"))
    private void auram$coreActivated(TileEnergyCore core, Operation<Void> original, MCDataInput data, ServerPlayer player, int id) {
        boolean wasActive = core.active.get();
        original.call(core);
        if (!wasActive && core.active.get()) {
            int tier = core.tier.get();
            DraconicProgress.work(player, "energy/active", 18);
            DraconicProgress.work(player, "energy/tier_" + tier, 12 + tier * 3);
        }
    }
}
