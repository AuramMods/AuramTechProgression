package art.arcane.auramtechprogression.compat.integrator;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.cyclops.integratedcrafting.inventory.container.ContainerPartInterfaceCrafting;

import java.util.ArrayList;

final class IntegratorCrafting {
    private IntegratorCrafting() {}

    static Runnable observe(AbstractContainerMenu menu, ServerPlayer player) {
        if (!(menu instanceof ContainerPartInterfaceCrafting crafting) || !crafting.stillValid(player)) return null;
        var part = crafting.getPartState().orElse(null);
        if (part == null) return null;
        var inventory = crafting.getContainerInventory();
        var before = new ArrayList<ItemStack>(inventory.getContainerSize());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) before.add(inventory.getItem(slot).copy());
        return () -> {
            var network = part.getCraftingNetwork();
            if (network == null) return;
            for (int slot = 0; slot < before.size(); slot++) {
                if (ItemStack.matches(before.get(slot), inventory.getItem(slot))) continue;
                var definition = part.getRecipesIndexed().get(slot);
                if (definition != null && network.getRecipeIndex(part.getChannelCrafting()).getRecipes().contains(definition)) {
                    IntegratorProgress.work(player, "craft/interface", 18, "crafting_network", 0, 0);
                    return;
                }
            }
        };
    }
}
