package art.arcane.auramtechprogression.mixin.thermodynamics;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity", remap = false)
public interface BurnerAccess {
    @Invoker("tryUpdateFuel")
    boolean auram$burn(ItemStack fuel, boolean force, boolean simulate);
}
