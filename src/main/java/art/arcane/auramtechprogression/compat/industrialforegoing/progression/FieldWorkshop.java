package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import com.buuz135.industrial.item.MobImprisonmentToolItem;
import com.buuz135.industrial.item.infinity.item.ItemInfinityDrill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;

final class FieldWorkshop {
    static boolean say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
        return true;
    }

    static boolean is(ItemStack stack, String path) {
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key.getNamespace().equals("industrialforegoing") && key.getPath().equals(path);
    }

    static int rank(ServerPlayer player, Perk perk, BlockPos pos) {
        int rank = IndustrialistAdaptations.benefit(player, perk);
        return rank > 0 && IndustrialistAdaptations.access(player, perk, pos) ? rank : 0;
    }

    static boolean place(ServerPlayer player, Perk perk, BlockPos pos, BlockState state) {
        var level = player.serverLevel();
        if (!IndustrialistAdaptations.access(player, perk, pos) || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(pos), entity -> entity.isPickable()).isEmpty()
                || level.getBlockEntity(pos) != null || !state.canSurvive(level, pos)
                || !(level.isEmptyBlock(pos) || level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) return false;
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        if (!level.setBlock(pos, state, 2)) return false;
        if (ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP) || level.getBlockState(pos) != state) {
            snapshot.restore(true, false);
            return false;
        }
        level.updateNeighborsAt(pos, state.getBlock());
        return true;
    }

    static void tap(LeftClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0) || !player.level().hasChunkAt(event.getPos())) return;
        var hand = player.getMainHandItem();
        var pos = event.getPos();
        var face = event.getFace() == null ? Direction.UP : event.getFace();
        boolean handled;
        if (is(hand, "latex_bucket") || hand.is(Items.SHEARS)) handled = RubberPatch.tap(player, pos, face);
        else if (hand.getItem() instanceof MobImprisonmentToolItem) handled = RescueCapsule.tap(player, pos);
        else if (hand.is(Items.BOWL)) handled = FloatingFarm.tap(player, pos, face);
        else if (hand.is(Items.BUCKET)) handled = FieldRefinery.tap(player, pos, face);
        else if (hand.getItem() instanceof ItemInfinityDrill) handled = TunnelStride.tap(player, pos);
        else if (HouseCall.box(hand) || hand.is(Items.FEATHER)) handled = HouseCall.tap(player, pos);
        else handled = LaserProspectus.tap(player, pos);
        if (handled) event.setCanceled(true);
    }

    static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        HouseCall.tick(player);
        TunnelStride.tick(player);
        if (player.tickCount % 20 == 0) {
            RescueCapsule.tick(player);
            LaserProspectus.tick(player);
            FloatingFarm.tick(player);
        }
    }

    static void clear(Player actor) {
        if (!(actor instanceof ServerPlayer player)) return;
        RescueCapsule.clear(player);
        FloatingFarm.clear(player);
        LaserProspectus.clear(player);
        HouseCall.clear(player);
        RubberPatch.clear(player);
    }
}
