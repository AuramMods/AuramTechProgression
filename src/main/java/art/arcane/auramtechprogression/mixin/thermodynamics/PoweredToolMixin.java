package art.arcane.auramtechprogression.mixin.thermodynamics;

import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsAdaptations;
import art.arcane.auramtechprogression.compat.thermal.ThermodynamicsProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = {"cofh.thermal.innovation.common.item.RFDrillItem", "cofh.thermal.innovation.common.item.RFSawItem"}, remap = false)
abstract class PoweredToolMixin {
    // mineBlock in the installed Forge jars
    @WrapOperation(method = "m_6813_", at = {
            @At(value = "INVOKE", target = "Lcofh/thermal/innovation/common/item/RFDrillItem;extractEnergy(Lnet/minecraft/world/item/ItemStack;IZ)I"),
            @At(value = "INVOKE", target = "Lcofh/thermal/innovation/common/item/RFSawItem;extractEnergy(Lnet/minecraft/world/item/ItemStack;IZ)I")
    })
    private int auram$poweredMining(@Coerce Object tool, ItemStack held, int requested, boolean simulate,
                                    Operation<Integer> original, ItemStack stack, Level level,
                                    BlockState target, BlockPos pos, LivingEntity actor) {
        if (simulate || !(actor instanceof ServerPlayer player) || !stack.isCorrectToolForDrops(target))
            return original.call(tool, held, requested, simulate);
        int reduction = ThermodynamicsAdaptations.benefit(player, ThermodynamicsAdaptations.Perk.DRIVE);
        int spent = original.call(tool, held, ThermodynamicsProgress.reduce(requested, reduction), false);
        if (spent > 0) ThermodynamicsProgress.work(player, "tool/mined", ThermodynamicsProgress.Activity.TOOL);
        return spent;
    }
}
