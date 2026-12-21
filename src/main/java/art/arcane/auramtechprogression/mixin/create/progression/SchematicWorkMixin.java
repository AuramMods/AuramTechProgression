package art.arcane.auramtechprogression.mixin.create.progression;

import art.arcane.auramtechprogression.compat.create.progression.Railhead;
import art.arcane.auramtechprogression.compat.create.progression.RailheadCargo;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.schematics.cannon.LaunchedItem;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SchematicannonBlockEntity.class, remap = false)
abstract class SchematicWorkMixin {
    @Shadow private boolean blockSkipped;
    @Unique private RailheadCargo auram$payment;
    @Unique private long auram$retry;

    @WrapOperation(method = {"tickPrinter", "tickPaperPrinter"}, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/schematics/cannon/SchematicannonBlockEntity;initializePrinter(Lnet/minecraft/world/item/ItemStack;)V"))
    private void auram$resume(SchematicannonBlockEntity cannon, ItemStack plan, Operation<Void> original) {
        CompoundTag cursor = new CompoundTag();
        if (Railhead.linked(cannon)) cannon.printer.write(cursor);
        var state = cannon.state;
        original.call(cannon, plan);
        if (cursor.contains("CurrentPos") && cannon.printer.isLoaded() && !cannon.printer.isErrored()) {
            cannon.printer.fromTag(cursor, false);
            cannon.state = state;
        }
    }

    @Inject(method = "tickPrinter", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/schematics/requirement/ItemRequirement;getRequiredItems()Ljava/util/List;"), cancellable = true)
    private void auram$freight(CallbackInfo callback, @Local ItemRequirement requirement) {
        var cannon = (SchematicannonBlockEntity) (Object) this;
        if (!Railhead.linked(cannon)) return;
        auram$payment = Railhead.supply(cannon, requirement);
        if (auram$payment != null) return;
        var items = requirement.getRequiredItems();
        cannon.missingItem = items.isEmpty() ? ItemStack.EMPTY : items.get(0).stack;
        cannon.state = SchematicannonBlockEntity.State.PAUSED;
        cannon.statusMsg = "missingBlock";
        cannon.sendUpdate = true;
        cannon.setChanged();
        auram$retry = cannon.getLevel().getGameTime() + 20;
        callback.cancel();
    }

    @WrapOperation(method = "tickPrinter", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/schematics/cannon/SchematicannonBlockEntity;grabItemsFromAttachedInventories(Lcom/simibubi/create/content/schematics/requirement/ItemRequirement$StackRequirement;Z)Z"))
    private boolean auram$paidFromTrain(SchematicannonBlockEntity cannon, ItemRequirement.StackRequirement item,
                                         boolean simulate, Operation<Boolean> original) {
        return auram$payment != null || original.call(cannon, item, simulate);
    }

    @WrapMethod(method = "tickPrinter")
    private void auram$paidShot(Operation<Void> original) {
        var cannon = (SchematicannonBlockEntity) (Object) this;
        if (cannon.hasCreativeCrate && Railhead.linked(cannon) && cannon.state != SchematicannonBlockEntity.State.STOPPED) {
            blockSkipped = false;
            return;
        }
        if (cannon.missingItem != null && cannon.state == SchematicannonBlockEntity.State.PAUSED
                && Railhead.linked(cannon) && cannon.getLevel().getGameTime() < auram$retry) {
            blockSkipped = false;
            return;
        }
        int fuelBefore = cannon.remainingFuel;
        int queuedBefore = cannon.flyingBlocks.size();
        try {
            original.call();
            if (blockSkipped && cannon.missingItem != null && Railhead.linked(cannon)) {
                cannon.missingItem = null;
                cannon.state = SchematicannonBlockEntity.State.RUNNING;
            }
        } finally {
            RailheadCargo payment = auram$payment;
            auram$payment = null;
            if (cannon.flyingBlocks.size() > queuedBefore) {
                if (payment != null || !cannon.hasCreativeCrate && cannon.remainingFuel < fuelBefore) {
                    Railhead.launched(cannon, payment != null);
                }
            } else if (payment != null) {
                payment.refund();
            }
        }
    }

    @WrapOperation(method = "tickFlyingBlocks", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/schematics/cannon/LaunchedItem;update(Lnet/minecraft/world/level/Level;)Z"))
    private boolean auram$land(LaunchedItem shot, Level level, Operation<Boolean> original) {
        if (!(level instanceof ServerLevel server) || shot.ticksRemaining > 0) return original.call(shot, level);
        return Railhead.impact((SchematicannonBlockEntity) (Object) this, shot, server);
    }
}
