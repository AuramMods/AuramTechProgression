package art.arcane.auramtechprogression.compat.pneumatics;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import me.desht.pneumaticcraft.api.PNCCapabilities;
import me.desht.pneumaticcraft.api.tileentity.IAirHandler;
import me.desht.pneumaticcraft.common.block.entity.ChargingStationBlockEntity;
import me.desht.pneumaticcraft.common.block.entity.UVLightBoxBlockEntity;
import me.desht.pneumaticcraft.common.inventory.AssemblyControllerMenu;
import me.desht.pneumaticcraft.common.inventory.ChargingStationMenu;
import me.desht.pneumaticcraft.common.inventory.UVLightBoxMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.UUID;
import java.util.WeakHashMap;

public final class PneumaticsMachines {
    private static final WeakHashMap<BlockEntity, Input> INPUTS = new WeakHashMap<>();

    private PneumaticsMachines() {}

    public static Runnable observe(AbstractContainerMenu menu, ServerPlayer player) {
        if (!GameplaySkillXp.eligible(player)) return null;
        if (menu instanceof UVLightBoxMenu uv && uv.te != null && uv.stillValid(player)) {
            var box = uv.te;
            var before = board(box);
            int beforeCount = before.getCount();
            var output = box.getOutputInventory().getStackInSlot(0);
            int outputCount = output.getCount();
            return () -> {
                loaded(player, box, before, beforeCount, board(box));
                if (outputCount > 0 && box.getOutputInventory().getStackInSlot(0).getCount() < outputCount
                        && UVLightBoxBlockEntity.getExposureProgress(output) > 0) {
                    PneumaticsProgress.work(player, "circuit/exposed", 14, "photolithography", 0, 0);
                }
            };
        }
        if (menu instanceof ChargingStationMenu charger && charger.te != null && charger.stillValid(player)) {
            var station = charger.te;
            var before = station.getChargingStack();
            int beforeCount = before.getCount();
            return () -> loaded(player, station, before, beforeCount, station.getChargingStack());
        }
        if (menu instanceof AssemblyControllerMenu assembly && assembly.te != null && assembly.stillValid(player)) {
            var controller = assembly.te;
            var before = controller.getPrimaryInventory().getStackInSlot(0).copy();
            return () -> PneumaticsWorkshop.slottedProgram(player, controller,
                    before, controller.getPrimaryInventory().getStackInSlot(0));
        }
        return null;
    }

    private static void loaded(ServerPlayer player, BlockEntity station, ItemStack before, int count, ItemStack after) {
        if (after == before && after.getCount() == count) return;
        INPUTS.remove(station);
        if (count == 0 && after.getCount() == 1) INPUTS.put(station, new Input(player.getUUID(), after));
    }

    private static ItemStack board(UVLightBoxBlockEntity box) {
        return box.getPrimaryInventory().getStackInSlot(UVLightBoxBlockEntity.PCB_SLOT);
    }

    public static int exposureInterval(UVLightBoxBlockEntity box, int ticks) {
        var player = contributor(box, board(box));
        return PneumaticsAdaptations.scale(ticks, PneumaticsAdaptations.benefit(player, PneumaticsAdaptations.Perk.UV));
    }

    public static void expose(UVLightBoxBlockEntity box, Runnable original) {
        var input = board(box);
        var player = contributor(box, input);
        original.run();
        if (player != null && board(box).isEmpty() && UVLightBoxBlockEntity.getExposureProgress(input) > 0) {
            INPUTS.remove(box);
            PneumaticsProgress.work(player, "circuit/exposed", 14, "photolithography", 3, 26);
        }
    }

    public static int chargeLimit(ChargingStationBlockEntity station, IAirHandler target, int rate) {
        var stack = station.getChargingStack();
        var player = contributor(station, stack);
        if (player == null || stack.getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).orElse(null) != target) return rate;
        return PneumaticsAdaptations.scale(rate, PneumaticsAdaptations.benefit(player, PneumaticsAdaptations.Perk.COUPLER));
    }

    public static void charge(ChargingStationBlockEntity station, Runnable original) {
        var stack = station.getChargingStack();
        var player = contributor(station, stack);
        var claim = player == null ? null : INPUTS.get(station);
        var air = claim == null || claim.paid ? null : stack.getCapability(PNCCapabilities.AIR_HANDLER_ITEM_CAPABILITY).orElse(null);
        int before = air == null ? -1 : air.getAir();
        original.run();
        if (air != null && air.getAir() > before && station.getChargingStack() == stack) {
            claim.paid = true;
            PneumaticsProgress.work(player, "air/charged_item", 12, "charging", 2, 20);
        }
    }

    private static ServerPlayer contributor(BlockEntity station, ItemStack stack) {
        var level = station.getLevel();
        if (level == null || level.isClientSide() || station.isRemoved()) return null;
        var input = INPUTS.get(station);
        if (input == null) return null;
        if (input.stack != stack || stack.isEmpty()) {
            INPUTS.remove(station);
            return null;
        }
        var server = level.getServer();
        var player = server == null ? null : server.getPlayerList().getPlayer(input.owner);
        return GameplaySkillXp.eligible(player) && player.level() == level
                && player.distanceToSqr(station.getBlockPos().getCenter()) <= 256 ? player : null;
    }

    private static final class Input {
        private final UUID owner;
        private final ItemStack stack;
        private boolean paid;

        private Input(UUID owner, ItemStack stack) {
            this.owner = owner;
            this.stack = stack;
        }
    }
}
