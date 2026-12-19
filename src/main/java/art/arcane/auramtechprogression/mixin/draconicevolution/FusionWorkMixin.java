package art.arcane.auramtechprogression.mixin.draconicevolution;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations;
import art.arcane.auramtechprogression.compat.draconicevolution.DraconicProgress;
import codechicken.lib.data.MCDataInput;
import com.brandon3055.draconicevolution.api.crafting.FusionRecipe;
import com.brandon3055.draconicevolution.api.crafting.IFusionInventory;
import com.brandon3055.draconicevolution.api.crafting.IFusionRecipe;
import com.brandon3055.draconicevolution.api.crafting.IFusionStateMachine;
import com.brandon3055.draconicevolution.api.crafting.IFusionStateMachine.FusionState;
import com.brandon3055.draconicevolution.blocks.tileentity.TileFusionCraftingCore;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;
import java.util.UUID;

@Mixin(value = TileFusionCraftingCore.class, remap = false)
abstract class FusionWorkMixin {
    private static final String OWNER = "auram.draconic.fusion.owner";
    private static final String BONUS = "auram.draconic.fusion.bonus";

    @Unique private int auram$extraTickCredit;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/brandon3055/draconicevolution/api/crafting/IFusionRecipe;tickFusionState(Lcom/brandon3055/draconicevolution/api/crafting/IFusionStateMachine;Lcom/brandon3055/draconicevolution/api/crafting/IFusionInventory;Lnet/minecraft/world/level/Level;)V"))
    private void auram$craftPhase(IFusionRecipe recipe, IFusionStateMachine machine, IFusionInventory inventory,
                                  Level level, Operation<Void> original) {
        TileFusionCraftingCore core = (TileFusionCraftingCore) (Object) this;
        var state = core.getPersistentData();
        if (machine.getFusionState() != FusionState.CRAFTING || !state.hasUUID(OWNER)) {
            original.call(recipe, machine, inventory, level);
            return;
        }

        // Native ingredient removal can clear the active recipe and cancel the tile before it publishes its output.
        UUID owner = state.getUUID(OWNER);
        int before = core.getOutputStack().getCount();
        int reduction = state.getInt(BONUS);
        original.call(recipe, machine, inventory, level);
        if (core.isCrafting() && machine.getFusionState() == FusionState.CRAFTING
                && recipe.getClass() == FusionRecipe.class && reduction > 0 && reduction <= 25) {
            int threshold = 100 - reduction;
            auram$extraTickCredit += reduction;
            if (auram$extraTickCredit >= threshold) {
                auram$extraTickCredit -= threshold;
                original.call(recipe, machine, inventory, level);
            }
        }

        if (!core.isCrafting() && core.getOutputStack().getCount() > before && level instanceof ServerLevel serverLevel) {
            DraconicProgress.fusion(serverLevel.getServer(), owner, core.getOutputStack(),
                    recipe.getRecipeTier().name().toLowerCase(Locale.ROOT));
            auram$clear(core);
        }
    }

    @ModifyVariable(method = "setCraftAnimation", at = @At("HEAD"), argsOnly = true)
    private int auram$shorterAnimation(int length) {
        TileFusionCraftingCore core = (TileFusionCraftingCore) (Object) this;
        return (int) DraconicAdaptations.reduced(length, core.getPersistentData().getInt(BONUS));
    }

    @WrapOperation(method = "receivePacketFromClient", at = @At(value = "INVOKE",
            target = "Lcom/brandon3055/draconicevolution/blocks/tileentity/TileFusionCraftingCore;startCraft()V"))
    private void auram$start(TileFusionCraftingCore core, Operation<Void> original, MCDataInput packet, ServerPlayer player, int id) {
        boolean wasCrafting = core.isCrafting();
        original.call(core);
        if (wasCrafting || !core.isCrafting() || !GameplaySkillXp.eligible(player)) return;
        var state = core.getPersistentData();
        state.putUUID(OWNER, player.getUUID());
        state.putInt(BONUS, DraconicAdaptations.benefit(player, DraconicAdaptations.Perk.FUSION));
        core.setChanged();
    }

    @Inject(method = "startCraft", at = @At("HEAD"))
    private void auram$clearForNewWork(CallbackInfo ci) {
        TileFusionCraftingCore core = (TileFusionCraftingCore) (Object) this;
        if (!core.isCrafting()) {
            auram$extraTickCredit = 0;
            auram$clear(core);
        }
    }

    @Inject(method = "cancelCraft", at = @At("RETURN"))
    private void auram$cancelled(CallbackInfo ci) {
        auram$clear((TileFusionCraftingCore) (Object) this);
    }

    private static void auram$clear(TileFusionCraftingCore core) {
        var state = core.getPersistentData();
        state.remove(OWNER);
        state.remove(BONUS);
    }
}
