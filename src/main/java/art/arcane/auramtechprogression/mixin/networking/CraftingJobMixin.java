package art.arcane.auramtechprogression.mixin.networking;

import appeng.core.sync.packets.CraftingJobStatusPacket;
import appeng.crafting.execution.CraftingCpuLogic;
import appeng.crafting.execution.ExecutingCraftingJob;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = CraftingCpuLogic.class, remap = false)
abstract class CraftingJobMixin {
    @WrapOperation(method = "notifyJobOwner", at = @At(value = "INVOKE",
            target = "Lappeng/api/features/IPlayerRegistry;getConnected(Lnet/minecraft/server/MinecraftServer;I)Lnet/minecraft/server/level/ServerPlayer;"))
    private ServerPlayer networking$completedJob(MinecraftServer server, int user, Operation<ServerPlayer> original,
                                                   ExecutingCraftingJob job, CraftingJobStatusPacket.Status status) {
        var player = original.call(server, user);
        if (status == CraftingJobStatusPacket.Status.FINISHED) {
            NetworkingProgress.work(player, "crafting/complete", 16, "autocrafting", 2, 26);
        }
        return player;
    }
}
