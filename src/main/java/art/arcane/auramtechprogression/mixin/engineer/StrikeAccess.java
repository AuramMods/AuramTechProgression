package art.arcane.auramtechprogression.mixin.engineer;

import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightningBolt.class)
public interface StrikeAccess {
    @Accessor("visualOnly") boolean auram$visualOnly();
}
