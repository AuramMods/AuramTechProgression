package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations.Perk;
import blusunrize.immersiveengineering.api.wires.IImmersiveConnectable;
import blusunrize.immersiveengineering.common.blocks.metal.ChargingStationBlockEntity;
import blusunrize.immersiveengineering.common.items.CoresampleItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;

final class FieldKit {
    static boolean is(ItemStack stack, String path) {
        return EngineerProgress.id(path).equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static boolean say(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
        return true;
    }

    static void point(ServerPlayer player, ParticleOptions particle, Vec3 point) {
        player.serverLevel().sendParticles(player, particle, true, point.x, point.y, point.z, 1, 0, 0, 0, 0);
    }

    static int rank(ServerPlayer player, Perk perk, BlockPos pos) {
        int rank = EngineerAdaptations.benefit(player, perk);
        return rank > 0 && EngineerAdaptations.access(player, perk, pos) ? rank : 0;
    }

    static void tap(LeftClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0) || !player.level().hasChunkAt(event.getPos())) return;
        var pos = event.getPos();
        var block = player.level().getBlockEntity(pos);
        var hand = player.getMainHandItem();
        if (block instanceof IImmersiveConnectable && LineCrew.tap(player, pos, event.getFace() == null ? Direction.UP : event.getFace())) event.setCanceled(true);
        else if (hand.is(Items.BOOK) || hand.is(Items.PAPER)) {
            if (SeedLibrary.tap(player, block)) event.setCanceled(true);
        } else if (hand.getItem() instanceof CoresampleItem || hand.is(Items.FILLED_MAP)) {
            if (CoreSurvey.tap(player, pos)) event.setCanceled(true);
        } else if (hand.is(Items.BRUSH) || hand.is(Items.FLINT_AND_STEEL)) {
            if (CreosoteTrail.tap(player, pos)) event.setCanceled(true);
        } else if (block instanceof ChargingStationBlockEntity charger && StormRailgun.tap(player, charger)) event.setCanceled(true);
        else if (is(hand, "biodiesel_bucket") && TowMotor.anchor(player, pos)) event.setCanceled(true);
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        LineCrew.tick(player);
        TowMotor.tick(player);
        if (player.tickCount % 5 == 0) {
            CreosoteTrail.tick(player);
            StormRailgun.tick(player);
            SeedLibrary.tick(player);
        }
    }

    static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity());
    }

    static void clear(net.minecraft.world.entity.player.Player actor) {
        if (!(actor instanceof ServerPlayer player)) return;
        LineCrew.clear(player);
        CreosoteTrail.clear(player);
        SeedLibrary.clear(player);
        StormRailgun.clear(player);
        TowMotor.clear(player);
    }
}
