package art.arcane.auramtechprogression.mixin.extremism;

import art.arcane.auramtechprogression.compat.extremereactors.ExtremismProgress;
import it.zerono.mods.zerocore.lib.multiblock.AbstractMultiblockController;
import it.zerono.mods.zerocore.lib.multiblock.IMultiblockPart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.UUID;

@Mixin(value = AbstractMultiblockController.class, remap = false)
public abstract class WorkshopOwnerMixin implements ExtremismProgress.OwnedWorkshop {
    @Shadow public abstract Level getWorld();
    @Shadow public abstract boolean isAssembled();
    @Shadow protected abstract Collection<IMultiblockPart<?>> getConnectedParts();

    @Unique private UUID auram$extremismOwner;

    @Override
    public UUID auram$extremismOwner() {
        return auram$extremismOwner;
    }

    @Inject(method = "checkIfMachineIsWhole", at = @At("RETURN"))
    private void auram$checkOwner(CallbackInfo callback) {
        auram$extremismOwner = !getWorld().isClientSide && isAssembled()
                ? ExtremismProgress.assembledOwner(getConnectedParts()) : null;
    }

    @Inject(method = "attachPart", at = @At("HEAD"))
    private void auram$controllerAttached(IMultiblockPart<?> part, CallbackInfo callback) {
        if (part instanceof BlockEntity block && ExtremismProgress.isController(block)) auram$extremismOwner = null;
    }

    @Inject(method = "detachPart", at = @At("HEAD"))
    private void auram$controllerDetached(IMultiblockPart<?> part, boolean chunkUnloading, CallbackInfo callback) {
        if (part instanceof BlockEntity block && ExtremismProgress.isController(block)) auram$extremismOwner = null;
    }
}
