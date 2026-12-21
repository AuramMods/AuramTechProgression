package art.arcane.auramtechprogression.mixin.optimization;

import art.arcane.auramtechprogression.compat.satiscraftory.OptimizationProgress;
import art.arcane.auramtechprogression.compat.satiscraftory.Traffic;
import art.arcane.auramtechprogression.compat.satiscraftory.BeltCrew;
import net.minecraft.core.BlockPos;
import art.arcane.satiscraftory.block.entity.ConveyorBlockEntity;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "art.arcane.satiscraftory.block.entity.ConveyorTransport", remap = false)
abstract class BeltTransportMixin {
    @Shadow @Final private ConveyorBlockEntity belt;
    @Unique private boolean auram$recipientWasFull;

    @ModifyReturnValue(method = {"resolveInputTargetPos", "resolveOutputTargetPos"}, at = @At("RETURN"))
    private BlockPos auram$bypass(BlockPos port) {
        return BeltCrew.redirect(belt, port);
    }

    @WrapOperation(method = "tryTransferToOutput", at = @At(value = "INVOKE", ordinal = 0, target =
            "Lart/arcane/satiscraftory/block/entity/ItemTransfers;insert(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$trackRefusal(IItemHandler inventory, ItemStack sent, boolean simulate, Operation<ItemStack> original) {
        var remainder = original.call(inventory, sent, simulate);
        if (simulate && !remainder.isEmpty()) {
            auram$recipientWasFull = true;
            Traffic.refused(belt, sent);
        }
        return remainder;
    }


    @WrapOperation(method = "tryTransferToOutput", at = @At(value = "INVOKE", ordinal = 1, target =
            "Lart/arcane/satiscraftory/block/entity/ItemTransfers;insert(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$delivered(IItemHandler inventory, ItemStack sent, boolean simulate, Operation<ItemStack> original) {
        var remainder = original.call(inventory, sent, simulate);
        if (!simulate && remainder.isEmpty() && !sent.isEmpty()) {
            OptimizationProgress.delivered(belt);
            if (auram$recipientWasFull) {
                auram$recipientWasFull = false;
                OptimizationProgress.work(OptimizationProgress.owner(belt), "belt/recovered", 8, "delivery_recovery", 0, 0);
            }
        }
        return remainder;
    }

    @ModifyReturnValue(method = "transferHeadTo", at = @At("RETURN"))
    private boolean auram$handedOff(boolean accepted) {
        if (accepted) OptimizationProgress.work(OptimizationProgress.owner(belt), "belt/link", 9, "delivery_chain", 1, 12);
        return accepted;
    }
}
