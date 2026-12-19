package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations;
import art.arcane.auramtechprogression.compat.create.progression.CreationistProgress;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.simibubi.create.compat.computercraft.AbstractComputerBehaviour;
import com.simibubi.create.compat.computercraft.events.ComputerEvent;
import com.simibubi.create.compat.computercraft.events.PackageEvent;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.crate.BottomlessItemHandler;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = PackagerBlockEntity.class, remap = false)
abstract class PackagerWorkMixin {
    @WrapOperation(method = "attemptToSend", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/compat/computercraft/AbstractComputerBehaviour;prepareComputerEvent(Lcom/simibubi/create/compat/computercraft/events/ComputerEvent;)V"))
    private void auram$rememberBox(AbstractComputerBehaviour computer, ComputerEvent event, Operation<Void> original,
                                   @Share("packed") LocalRef<ItemStack> packed) {
        original.call(computer, event);
        var tile = (PackagerBlockEntity) (Object) this;
        if (event instanceof PackageEvent pkg && !(tile.targetInventory.getInventory() instanceof BottomlessItemHandler)) {
            packed.set(pkg.box);
        }
    }

    @Inject(method = "attemptToSend", at = @At("RETURN"))
    private void auram$packedStock(List<PackagingRequest> requests, CallbackInfo ci,
                                   @Share("packed") LocalRef<ItemStack> packed) {
        ItemStack box = packed.get();
        if (box != null && !box.isEmpty()) {
            CreationistProgress.packaged((PackagerBlockEntity) (Object) this, !PackageItem.getAddress(box).isBlank());
        }
    }

    @WrapOperation(method = "unwrapBox", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/compat/computercraft/AbstractComputerBehaviour;prepareComputerEvent(Lcom/simibubi/create/compat/computercraft/events/ComputerEvent;)V"))
    private void auram$acceptedPackage(AbstractComputerBehaviour computer, ComputerEvent event, Operation<Void> original) {
        original.call(computer, event);
        var tile = (PackagerBlockEntity) (Object) this;
        if (!(event instanceof PackageEvent pkg) || tile.targetInventory.getInventory() instanceof BottomlessItemHandler) return;
        CreationistProgress.work(tile, "freight/unwrap", 16, 2, 36);
        if (!PackageItem.getAddress(pkg.box).isBlank()) {
            CreationistProgress.work(tile, "freight/receive", 18, 0, 0);
        }
    }

    @WrapMethod(method = "activate")
    private void auram$dispatchCooldown(Operation<Void> original) {
        var tile = (PackagerBlockEntity) (Object) this;
        ItemStack prior = tile.heldBox;
        int before = tile.buttonCooldown;
        original.call();
        if (before <= 0 && tile.buttonCooldown > 0 && prior.isEmpty() && !tile.heldBox.isEmpty()
                && !(tile.targetInventory.getInventory() instanceof BottomlessItemHandler)) {
            tile.buttonCooldown = CreationistAdaptations.dispatchCooldown(tile, tile.buttonCooldown);
        }
    }
}
