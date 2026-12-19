package art.arcane.auramtechprogression.mixin.networking;

import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = StorageHelper.class, remap = false)
abstract class StorageTransferMixin {
    @Inject(method = "poweredInsert(Lappeng/api/networking/energy/IEnergySource;Lappeng/api/storage/MEStorage;Lappeng/api/stacks/AEKey;JLappeng/api/networking/security/IActionSource;Lappeng/api/config/Actionable;)J",
            at = @At("RETURN"))
    private static void networking$insert(IEnergySource power, MEStorage inventory, AEKey key, long amount,
                                         IActionSource source, Actionable mode, CallbackInfoReturnable<Long> ci) {
        if (mode == Actionable.MODULATE && ci.getReturnValueJ() > 0) {
            auram$recordTransfer(power, key, source, "in");
        }
    }

    @Inject(method = "poweredExtraction(Lappeng/api/networking/energy/IEnergySource;Lappeng/api/storage/MEStorage;Lappeng/api/stacks/AEKey;JLappeng/api/networking/security/IActionSource;Lappeng/api/config/Actionable;)J",
            at = @At("RETURN"))
    private static void networking$extract(IEnergySource power, MEStorage inventory, AEKey key, long amount,
                                          IActionSource source, Actionable mode, CallbackInfoReturnable<Long> ci) {
        if (mode == Actionable.MODULATE && ci.getReturnValueJ() > 0) {
            auram$recordTransfer(power, key, source, "out");
        }
    }

    private static void auram$recordTransfer(IEnergySource power, AEKey key, IActionSource source, String direction) {
        source.player().ifPresent(player -> {
            NetworkingProgress.storage(player, key, direction);
            if (key instanceof AEItemKey && player instanceof ServerPlayer serverPlayer) {
                NetworkingProgress.umbralStorage(serverPlayer, power, direction);
            }
        });
    }
}
