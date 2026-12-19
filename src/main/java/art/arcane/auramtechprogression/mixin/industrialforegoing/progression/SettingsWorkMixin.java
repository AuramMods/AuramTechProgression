package art.arcane.auramtechprogression.mixin.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistProgress;
import com.buuz135.industrial.api.IMachineSettings;
import com.buuz135.industrial.item.MachineSettingCopier;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MachineSettingCopier.class, remap = false)
abstract class SettingsWorkMixin {
    @WrapOperation(method = "useOn", remap = true, at = @At(value = "INVOKE",
            target = "Lcom/buuz135/industrial/api/IMachineSettings;loadSettings(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/nbt/CompoundTag;)V"))
    private void auram$appliedSettings(IMachineSettings machine, Player user, CompoundTag layout, Operation<Void> original) {
        original.call(machine, user, layout);
        if (!layout.isEmpty()) IndustrialistProgress.tool(user, "transport/settings", 14);
    }
}
