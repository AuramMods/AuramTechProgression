package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.fml.ModList;
import org.cyclops.integrateddynamics.blockentity.BlockEntityMechanicalSqueezer;
import org.cyclops.integrateddynamics.inventory.container.ContainerMechanicalSqueezer;

public final class IntegratorMenus {
    private IntegratorMenus() {}

    public static Runnable observe(AbstractContainerMenu menu, ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player)) return null;
        if (menu instanceof ContainerMechanicalSqueezer machine) {
            BlockEntityMechanicalSqueezer press = machine.getTileSupplier().orElse(null);
            if (press == null || press.isRemoved()) return null;
            var before = press.getInventory().getItem(press.getInputSlots()[0]).copy();
            return () -> IntegratorMachines.loadedPress(player, press, before);
        }
        return ModList.get().isLoaded("integratedcrafting") ? IntegratorCrafting.observe(menu, player) : null;
    }
}
