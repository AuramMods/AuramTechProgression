package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.me.storage.NetworkStorage;
import art.arcane.auramtechprogression.compat.networking.PriorityFreight;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = NetworkStorage.class, remap = false)
abstract class BusBudgetMixin {
    @WrapMethod(method = "extract")
    private long networking$reserve(AEKey key, long amount, Actionable mode, IActionSource actor, Operation<Long> original) {
        return PriorityFreight.extract((NetworkStorage) (Object) this, key, amount, mode, actor, original);
    }
}
