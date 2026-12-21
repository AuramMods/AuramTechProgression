package art.arcane.auramtechprogression.mixin.enderio.progression;

import com.enderio.enderio.content.tools.vials.SoulVialItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;
import java.util.function.Consumer;

@Mixin(value = SoulVialItem.class, remap = false)
public interface VialAccess {
    @Invoker("catchEntity")
    static Optional<ItemStack> auram$catch(ItemStack stack, LivingEntity entity, Consumer<Component> notify) {
        throw new AssertionError();
    }

    @Invoker("releaseEntity")
    static InteractionResult auram$release(Level level, ItemStack stack, Direction side, BlockPos pos, Runnable consumed) {
        throw new AssertionError();
    }
}
