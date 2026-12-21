package art.arcane.auramtechprogression.mixin.mekanism.progression;

import art.arcane.auramtechprogression.compat.mekanism.InfusionTap;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mekanism.common.tile.factory.TileEntityMetallurgicInfuserFactory;
import art.arcane.auramtechprogression.compat.mekanism.MekanistProgress;
import mekanism.api.recipes.MekanismRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import mekanism.common.recipe.lookup.IRecipeLookupHandler;
import mekanism.common.recipe.lookup.monitor.RecipeCacheLookupMonitor;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RecipeCacheLookupMonitor.class, remap = false)
abstract class RecipeWorkMixin {
    @Shadow @Final private IRecipeLookupHandler<?> handler;
    @Shadow @Final protected int cacheIndex;

    @WrapMethod(method = "updateAndProcess()Z")
    private boolean auram$lane(Operation<Boolean> original) {
        return handler instanceof TileEntityMetallurgicInfuserFactory factory
                ? InfusionTap.process(factory, cacheIndex, original::call) : original.call();
    }

    @Inject(method = "createNewCachedRecipe", at = @At("RETURN"))
    private void auram$trackNativeWork(MekanismRecipe recipe, int index, CallbackInfoReturnable<CachedRecipe<?>> result) {
        var cache = result.getReturnValue();
        if (cache == null || !(handler instanceof TileEntityMekanism tile) || tile.isRemote()) return;
        var machine = MekanistProgress.Machine.of(tile);
        if (machine == null) return;
        var access = (CachedWorkAccess) cache;
        var onFinish = access.auram$completion();
        cache.setOnFinish(() -> {
            onFinish.run();
            MekanistProgress.completed(tile, machine, recipe);
        });
    }
}
