package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.compat.computercraft.AbstractComputerBehaviour;
import com.simibubi.create.compat.computercraft.events.ComputerEvent;
import com.simibubi.create.compat.computercraft.events.PackageEvent;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FrogportBlockEntity.class, remap = false)
abstract class FrogportWorkMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/compat/computercraft/AbstractComputerBehaviour;prepareComputerEvent(Lcom/simibubi/create/compat/computercraft/events/ComputerEvent;)V"))
    private void auram$completedPortTransfer(AbstractComputerBehaviour computer, ComputerEvent event, Operation<Void> original) {
        original.call(computer, event);
        if (!(event instanceof PackageEvent pkg)) return;
        var tile = (FrogportBlockEntity) (Object) this;
        if ("package_received".equals(pkg.status)) {
            CreationistProgress.work(tile, "freight/frogport", 19, 2, 36);
            if (!PackageItem.getAddress(pkg.box).isBlank()) {
                CreationistProgress.work(tile, "freight/receive", 18, 0, 0);
            }
        }
    }
}
