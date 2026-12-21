package art.arcane.auramtechprogression.mixin.tconstruct.progression;

import art.arcane.auramtechprogression.compat.forging.ForgingProgress;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraftforge.fluids.FluidStack;
import slimeknights.tconstruct.common.TinkerTags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import slimeknights.tconstruct.library.recipe.casting.ICastingRecipe;
import slimeknights.tconstruct.smeltery.block.entity.CastingBlockEntity;

import static slimeknights.tconstruct.smeltery.block.entity.CastingBlockEntity.INPUT;
import static slimeknights.tconstruct.smeltery.block.entity.CastingBlockEntity.OUTPUT;

@Mixin(value = CastingBlockEntity.class, remap = false)
abstract class CastingWorkMixin {
    @Shadow private ICastingRecipe currentRecipe;
    @Unique private static final String AURAM_CAST = "auramForgingCast";
    @Unique private ItemStack auram$cooled = ItemStack.EMPTY;
    @Unique private ResourceLocation auram$castRecipe;
    @Unique private boolean auram$metal;
    @Unique private boolean auram$swappingSlots;

    @Inject(method = "serverTick", at = @At(value = "INVOKE",
            target = "Lslimeknights/tconstruct/smeltery/block/entity/CastingBlockEntity;reset()V"))
    private void auram$rememberCooled(Level world, BlockPos pos, CallbackInfo ci, @Local ItemStack result, @Local FluidStack melt) {
        auram$metal = melt.getFluid().is(TinkerTags.Fluids.METAL_TOOLTIPS);
        auram$cooled = result;
        auram$castRecipe = currentRecipe.getId();
        ((CastingBlockEntity) (Object) this).setChanged();
    }

    @WrapOperation(method = "interact", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraftforge/items/ItemHandlerHelper;giveItemToPlayer(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V"))
    private void auram$collectCooled(Player actor, ItemStack stack, int preferredSlot, Operation<Void> original) {
        if (stack != auram$cooled || stack.isEmpty() || auram$castRecipe == null) {
            original.call(actor, stack, preferredSlot);
            return;
        }
        ResourceLocation recipe = auram$castRecipe;
        auram$cooled = ItemStack.EMPTY;
        auram$castRecipe = null;
        if (actor instanceof ServerPlayer player && GameplaySkillXp.eligible(player)) {
            ItemStack earned = stack.copy();
            original.call(actor, stack, preferredSlot);
            ForgingProgress.cast(player, recipe, earned, auram$metal);
        } else {
            original.call(actor, stack, preferredSlot);
        }
    }

    @Inject(method = "swap", at = @At("HEAD"))
    private void auram$startSwap(CallbackInfo ci) {
        auram$swappingSlots = true;
    }

    @Inject(method = "swap", at = @At("RETURN"))
    private void auram$endSwap(CallbackInfo ci) {
        auram$swappingSlots = false;
    }

    @Inject(method = "setItem", at = @At("HEAD"), remap = true)
    private void auram$discardRemovedCast(int slot, ItemStack replacement, CallbackInfo ci) {
        if (auram$swappingSlots || auram$cooled.isEmpty() || replacement == auram$cooled
                || (slot != INPUT && slot != OUTPUT)) return;
        var table = (CastingBlockEntity) (Object) this;
        if (table.getItem(slot) == auram$cooled && table.getItem(slot == INPUT ? OUTPUT : INPUT) != auram$cooled) {
            auram$cooled = ItemStack.EMPTY;
            auram$castRecipe = null;
        }
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"), remap = true)
    private void auram$saveCast(CompoundTag tag, CallbackInfo ci) {
        if (auram$cooled.isEmpty() || auram$castRecipe == null) return;
        var table = (CastingBlockEntity) (Object) this;
        int slot = table.getItem(INPUT) == auram$cooled ? INPUT : table.getItem(OUTPUT) == auram$cooled ? OUTPUT : -1;
        if (slot < 0) return;
        var receipt = new CompoundTag();
        receipt.putByte("slot", (byte) slot);
        receipt.putString("recipe", auram$castRecipe.toString());
        receipt.putBoolean("metal", auram$metal);
        tag.put(AURAM_CAST, receipt);
    }

    @Inject(method = "load", at = @At("TAIL"), remap = true)
    private void auram$loadCast(CompoundTag tag, CallbackInfo ci) {
        auram$cooled = ItemStack.EMPTY;
        auram$castRecipe = null;
        var receipt = tag.getCompound(AURAM_CAST);
        if (!receipt.contains("slot", Tag.TAG_BYTE)) return;
        int slot = receipt.getByte("slot");
        if (slot != INPUT && slot != OUTPUT) return;
        auram$cooled = ((CastingBlockEntity) (Object) this).getItem(slot);
        auram$metal = receipt.getBoolean("metal");
        auram$castRecipe = ResourceLocation.tryParse(receipt.getString("recipe"));
    }
}
