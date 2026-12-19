package art.arcane.auramtechprogression.compat.integrator;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integratedterminals.inventory.container.ContainerTerminalCraftingJobs;
import org.cyclops.integratedterminals.inventory.container.ContainerTerminalStorageBase;
import org.cyclops.integratedterminals.inventory.container.ContainerTerminalStorageItem;

final class IntegratorTerminals {
    private IntegratorTerminals() {}

    static void opened(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu instanceof ContainerTerminalStorageBase<?> storage) {
            storage.getNetwork().filter(INetwork::isInitialized).filter(network -> !network.isKilled()).ifPresent(network -> {
                String proof = menu instanceof ContainerTerminalStorageItem ? "terminal/portable" : "terminal/storage";
                IntegratorProgress.work(player, proof, 10, "terminals", 0, 0);
                NetworkHelpers.getEnergyNetwork(network).ifPresent(energy -> {
                    if (energy.hasPositions()) IntegratorProgress.work(player, "terminal/energy", 13, "terminals", 0, 0);
                });
            });
        } else if (menu instanceof ContainerTerminalCraftingJobs jobs) {
            jobs.getNetwork().ifPresent(network -> {
                if (network.isInitialized() && !network.isKilled()) {
                    IntegratorProgress.work(player, "terminal/jobs", 10, "terminals", 0, 0);
                }
            });
        }
    }
}
