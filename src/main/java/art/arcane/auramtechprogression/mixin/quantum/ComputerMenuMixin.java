package art.arcane.auramtechprogression.mixin.quantum;

import art.arcane.auramtechprogression.compat.quantum.QuantumProgress;
import com.acikek.qcraft.block.quantum_computer.QuantumComputer;
import com.acikek.qcraft.block.quantum_computer.QuantumComputerBlockEntity;
import com.acikek.qcraft.block.quantum_computer.QuantumComputerMenu;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = QuantumComputerMenu.class, remap = false)
abstract class ComputerMenuMixin {
    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lcom/acikek/qcraft/block/quantum_computer/QuantumComputerBlockEntity;)V",
            at = @At("RETURN"))
    private void auram$recordAlignedStation(int id, Inventory inventory, QuantumComputerBlockEntity computer, CallbackInfo ci) {
        var menu = (QuantumComputerMenu) (Object) this;
        if (menu.getStatus() == QuantumComputer.Status.READY)
            QuantumProgress.work(inventory.player, "station/aligned", 8, "station", 0, 0);
    }
}
