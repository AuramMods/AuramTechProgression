package art.arcane.auramtechprogression.mixin.projectred;

import art.arcane.auramtechprogression.compat.projectred.ElectricianProgress;
import codechicken.lib.data.MCDataInput;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mrtjp.projectred.expansion.inventory.container.ProjectBenchMenu;
import mrtjp.projectred.expansion.item.RecipePlanItem;
import mrtjp.projectred.expansion.tile.ProjectBenchBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ProjectBenchBlockEntity.class, remap = false)
abstract class ProjectBenchMixin {
    @WrapOperation(method = "receiveUpdateFromClient", at = @At(value = "INVOKE",
            target = "Lmrtjp/projectred/expansion/tile/ProjectBenchBlockEntity;writePlan()V"), require = 1)
    private void auram$notePlan(ProjectBenchBlockEntity bench, Operation<Void> original,
                                int key, MCDataInput input, ServerPlayer player) {
        ItemStack before = bench.getPlanInventory().getItem(0).copy();
        original.call(bench);
        ItemStack after = bench.getPlanInventory().getItem(0);
        if (player.containerMenu instanceof ProjectBenchMenu menu && menu.getProjectBenchTile() == bench
                && menu.stillValid(player) && RecipePlanItem.hasRecipeInside(after)
                && !ItemStack.isSameItemSameTags(before, after)) {
            ElectricianProgress.work(player, "workshop/plan", 14, "bench", 2, 18);
        }
    }
}
