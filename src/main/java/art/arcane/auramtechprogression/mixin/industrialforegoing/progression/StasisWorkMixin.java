package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.misc.tile.StasisChamberTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = StasisChamberTile.class, remap = false)
abstract class StasisWorkMixin {
    @WrapOperation(method = "work", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/entity/Mob;setNoAi(Z)V"))
    private void auram$frozeCreature(Mob creature, boolean frozen, Operation<Void> original,
                                     @Share("recorded") LocalBooleanRef recorded) {
        original.call(creature, frozen);
        if (frozen && !recorded.get()) {
            IndustrialistProgress.work((StasisChamberTile) (Object) this, "work/stasis", 17, 2, 26);
            recorded.set(true);
        }
    }
}
