package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.block.agriculturehusbandry.tile.MobCrusherTile;
import com.buuz135.industrial.block.tile.IndustrialWorkingTile;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = MobCrusherTile.class, remap = false)
abstract class CrusherWorkMixin {
    @WrapMethod(method = {"instantKill", "damage"})
    private IndustrialWorkingTile<?>.WorkAction auram$processedMob(Mob entity, FakePlayer player,
                                                                    Operation<IndustrialWorkingTile<?>.WorkAction> original) {
        var result = original.call(entity, player);
        if (!entity.isAlive()) IndustrialistProgress.work((MobCrusherTile) (Object) this, "farm/crush", 18, 2, 32);
        return result;
    }
}
