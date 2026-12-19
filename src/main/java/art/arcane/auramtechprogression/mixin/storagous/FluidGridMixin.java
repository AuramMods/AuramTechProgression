package art.arcane.auramtechprogression.mixin.storagous;

import art.arcane.auramtechprogression.compat.storagous.StoragousProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.apiimpl.network.grid.handler.FluidGridHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FluidGridHandler.class, remap = false)
abstract class FluidGridMixin {
    @WrapOperation(method = "lambda$onExtract$0", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;extractFluid(Lnet/minecraftforge/fluids/FluidStack;ILcom/refinedmods/refinedstorage/api/util/Action;)Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack auram$extractedFluid(INetwork network, FluidStack requested, int amount, Action action, Operation<FluidStack> original,
                                          @Local(argsOnly = true) ServerPlayer player) {
        var received = original.call(network, requested, amount, action);
        if (action == Action.PERFORM && !received.isEmpty()) StoragousProgress.grid(player, "fluid", "out");
        return received;
    }

    @WrapOperation(method = "onInsert", at = @At(value = "INVOKE",
            target = "Lcom/refinedmods/refinedstorage/api/network/INetwork;insertFluid(Lnet/minecraftforge/fluids/FluidStack;ILcom/refinedmods/refinedstorage/api/util/Action;)Lnet/minecraftforge/fluids/FluidStack;"))
    private FluidStack auram$insertedFluid(INetwork network, FluidStack stack, int amount, Action action, Operation<FluidStack> original,
                                         @Local(argsOnly = true) ServerPlayer player) {
        var remainder = original.call(network, stack, amount, action);
        if (action == Action.PERFORM && remainder.getAmount() < amount) StoragousProgress.grid(player, "fluid", "in");
        return remainder;
    }
}
