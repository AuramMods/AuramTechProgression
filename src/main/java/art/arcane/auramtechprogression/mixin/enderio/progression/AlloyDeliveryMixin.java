package art.arcane.auramtechprogression.mixin.enderio.progression;

import art.arcane.auramtechprogression.compat.enderio.AlloyLock;
import com.enderio.enderio.api.conduits.Conduit;
import com.enderio.enderio.api.conduits.connection.ConduitBlockConnection;
import com.enderio.enderio.api.conduits.network.ConduitNetwork;
import com.enderio.enderio.content.conduits.type.item.ItemConduitTicker;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = ItemConduitTicker.class, remap = false)
abstract class AlloyDeliveryMixin {
    @Unique private ServerLevel auram$level;

    @WrapMethod(method = "tickNetwork")
    private void auram$network(ServerLevel level, ConduitNetwork network, List<Holder<Conduit<?, ?>>> conduits, Operation<Void> original) {
        var previous = auram$level;
        auram$level = level;
        try {
            original.call(level, network, conduits);
        } finally {
            auram$level = previous;
        }
    }

    @WrapOperation(method = "tickChannel", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/items/ItemHandlerHelper;insertItem(Lnet/minecraftforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack auram$sort(IItemHandler handler, ItemStack stack, boolean simulate, Operation<ItemStack> original,
                                 @Local(ordinal = 0) ConduitBlockConnection source, @Local(ordinal = 1) ConduitBlockConnection target) {
        return AlloyLock.insert(auram$level, source, target, handler, stack, simulate, original);
    }
}
