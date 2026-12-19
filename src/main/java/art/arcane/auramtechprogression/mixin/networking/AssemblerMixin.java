package art.arcane.auramtechprogression.mixin.networking;

import appeng.blockentity.crafting.MolecularAssemblerBlockEntity;
import art.arcane.auramtechprogression.compat.networking.NetworkingAdaptations;
import art.arcane.auramtechprogression.compat.networking.NetworkingProgress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import appeng.api.networking.ticking.TickRateModulation;

@Mixin(value = MolecularAssemblerBlockEntity.class, remap = false)
abstract class AssemblerMixin {
    @ModifyArg(method = "userPower", index = 0, at = @At(value = "INVOKE",
            target = "Lappeng/api/networking/energy/IEnergyService;extractAEPower(DLappeng/api/config/Actionable;Lappeng/api/config/PowerMultiplier;)D"))
    private double networking$paidRate(double energy) {
        var machine = (MolecularAssemblerBlockEntity) (Object) this;
        var player = NetworkingProgress.owner(machine.getMainNode().getNode());
        int bonus = NetworkingAdaptations.benefit(player, NetworkingAdaptations.Perk.ASSEMBLE);
        return energy * (1.0 + bonus / 100.0);
    }

    @Inject(method = "tickingRequest", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lappeng/crafting/CraftingEvent;fireAutoCraftingEvent(Lnet/minecraft/world/level/Level;Lappeng/api/crafting/IPatternDetails;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/Container;)V"))
    private void networking$assembled(CallbackInfoReturnable<TickRateModulation> ci) {
        var machine = (MolecularAssemblerBlockEntity) (Object) this;
        var player = NetworkingProgress.owner(machine.getMainNode().getNode());
        NetworkingProgress.work(player, "assembler/work", 13, "assembling", 1, 20);
    }
}
