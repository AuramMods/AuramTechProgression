package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import com.brandon3055.brandonscore.utils.TargetPos;
import com.brandon3055.draconicevolution.items.tools.Dislocator;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = Dislocator.class, remap = false)
abstract class TeleportWorkMixin {
    @WrapMethod(method = "dislocateEntity")
    private Entity auram$personalTravel(ItemStack stack, Entity actor, Entity target, TargetPos destination,
                                       Operation<Entity> original) {
        var origin = target.position();
        var dimension = target.level().dimension();
        Entity result = original.call(stack, actor, target, destination);
        if (actor instanceof ServerPlayer player && actor == target && result != null
                && (dimension != result.level().dimension() || origin.distanceToSqr(result.position()) >= 1)) {
            DraconicProgress.repeat(player, "transport/teleported", 14, 1, 24);
        }
        return result;
    }
}
