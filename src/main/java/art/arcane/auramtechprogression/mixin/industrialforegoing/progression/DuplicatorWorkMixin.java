package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.agriculturehusbandry.tile.MobDuplicatorTile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MobDuplicatorTile.class, remap = false)
abstract class DuplicatorWorkMixin {
    @WrapOperation(method = "work", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean auram$spawnedCreature(Level level, Entity creature, Operation<Boolean> original) {
        boolean accepted = original.call(level, creature);
        if (accepted) IndustrialistProgress.work((MobDuplicatorTile) (Object) this, "farm/duplicate", 19, 2, 32);
        return accepted;
    }
}
