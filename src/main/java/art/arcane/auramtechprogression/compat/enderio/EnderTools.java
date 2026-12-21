package art.arcane.auramtechprogression.compat.enderio;

import art.arcane.auramtechprogression.compat.enderio.EnderAdaptations.Perk;
import com.enderio.enderio.content.machines.alloy.AlloySmelterBlockEntity;
import com.enderio.enderio.content.machines.alloy.AlloySmeltingRecipe;
import com.enderio.enderio.content.machines.obelisks.weather.WeatherObeliskBlockEntity;
import com.enderio.enderio.content.machines.sag_mill.SagMillBlockEntity;
import com.enderio.enderio.content.machines.stirling_generator.StirlingGeneratorBlockEntity;
import com.enderio.enderio.content.machines.vat.VatBlockEntity;
import com.enderio.enderio.foundation.block.entity.MachineBlockEntity;
import com.enderio.enderio.integration.gamestages.StageRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;

public final class EnderTools {
    public static void record(BlockEntity machine, Object recipe) {
        if (machine instanceof AlloySmelterBlockEntity && recipe instanceof AlloySmeltingRecipe alloy && !alloy.isSmelting()) {
            EnderProgress.mark(machine, "alloy");
        } else if (machine instanceof SagMillBlockEntity mill) {
            var input = SagMillBlockEntity.INPUT.getItemStack(mill);
            if (input.is(Tags.Items.ORES) || input.is(Tags.Items.RAW_MATERIALS)) EnderProgress.mark(machine, "ore");
        }
    }

    static boolean item(ItemStack stack, String path) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(EnderProgress.id(path));
    }

    static int rank(ServerPlayer player, BlockEntity target, Perk perk) {
        if (target == null || target.isRemoved() || target.getLevel() != player.level()
                || !EnderAdaptations.access(player, perk, target.getBlockPos())) return 0;
        if (target instanceof MachineBlockEntity machine && (EnderProgress.owner(machine) != player
                || !StageRules.permitsMachineMenu(player, machine)
                || !StageRules.permitsMachineAutomation(player.serverLevel(), machine))) return 0;
        return EnderAdaptations.benefit(player, perk);
    }

    static void tap(LeftClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isAlive() || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0)
                || !player.level().hasChunkAt(event.getPos())) return;
        var held = player.getMainHandItem();
        if (held.isEmpty() || !StageRules.permitsItem(player, held)) return;
        var other = player.getOffhandItem();
        var machine = player.level().getBlockEntity(event.getPos());
        if (other.is(Items.FIREWORK_ROCKET) && (held.is(Items.CLOCK) || held.is(Items.FEATHER))) {
            if (ObeliskFront.mark(player, event.getPos(), held.is(Items.FEATHER))) event.setCanceled(true);
        } else if (machine instanceof StirlingGeneratorBlockEntity generator && held.is(Items.REDSTONE)) {
            if (BlackStart.tap(player, generator, other.is(Items.REDSTONE_TORCH))) event.setCanceled(true);
        } else if (machine instanceof SagMillBlockEntity mill && item(held, "conduit_probe")) {
            if (ConduitLens.tap(player, mill, other)) event.setCanceled(true);
        } else if (machine instanceof AlloySmelterBlockEntity smelter) {
            if (AlloyLock.tap(player, smelter, held, other)) event.setCanceled(true);
        } else if (machine instanceof WeatherObeliskBlockEntity obelisk && held.is(Items.FIREWORK_ROCKET)) {
            if (ObeliskFront.tap(player, obelisk)) event.setCanceled(true);
        } else if (machine != null && held.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).isPresent()
                && (machine instanceof VatBlockEntity || machine.getCapability(ForgeCapabilities.FLUID_HANDLER, event.getFace()).isPresent())) {
            if (FieldDistillery.tap(player, machine, event.getFace(), other.is(Items.HOPPER))) event.setCanceled(true);
        }
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        LongShot.tick(player);
        if (player.tickCount % 20 == 0) {
            BlackStart.tick(player);
            FieldDistillery.tick(player);
        }
    }

    static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BlackStart.clear(player);
            FieldDistillery.clear(player);
            ObeliskFront.clear(player);
            LongShot.clear(player);
        }
    }

    static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }
}
