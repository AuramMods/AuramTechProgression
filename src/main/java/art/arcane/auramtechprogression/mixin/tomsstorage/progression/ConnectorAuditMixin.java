package art.arcane.auramtechprogression.mixin.tomsstorage.progression;

import art.arcane.auramtechprogression.compat.accounting.AccountingAdaptations;
import art.arcane.auramtechprogression.compat.accounting.AccountingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.tom.storagemod.block.InventoryConnectorBlock;
import com.tom.storagemod.tile.InventoryConnectorBlockEntity;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = InventoryConnectorBlock.class, remap = false)
abstract class ConnectorAuditMixin {
    @WrapOperation(method = "use", remap = true, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/tom/storagemod/tile/InventoryConnectorBlockEntity;getUsage()Lnet/minecraft/util/Tuple;"))
    private Tuple<Integer, Integer> auram$audit(InventoryConnectorBlockEntity connector,
                                                  Operation<Tuple<Integer, Integer>> original,
                                                  @Local(argsOnly = true) Player player) {
        Tuple<Integer, Integer> usage = original.call(connector);
        AccountingProgress.audited(player, usage.getA());
        AccountingAdaptations.showAudit(player, connector, usage.getA(), usage.getB());
        return usage;
    }
}
