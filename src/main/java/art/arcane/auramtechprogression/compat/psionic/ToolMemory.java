package art.arcane.auramtechprogression.compat.psionic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import vazkii.psi.api.PsiAPI;
import vazkii.psi.api.cad.ICAD;
import vazkii.psi.common.core.handler.PlayerDataHandler;
import vazkii.psi.common.item.ItemCAD;
import vazkii.psi.common.item.tool.IPsimetalTool;
import vazkii.psi.common.spell.selector.PieceSelectorBlockBroken;

import static art.arcane.auramtechprogression.compat.psionic.PsiControls.tell;
import static art.arcane.auramtechprogression.compat.psionic.PsionicAdaptations.Perk.REPAIR;

final class ToolMemory {
    private BlockPos first;
    private BlockPos last;
    private Direction face;

    static void hit(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
                || event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY || !player.canReach(event.getPos(), 0)
                || !(event.getItemStack().getItem() instanceof IPsimetalTool tool) || !tool.isEnabled(event.getItemStack())
                || !PsionicAdaptations.permits(player, REPAIR, 1, event.getPos(), true)) return;
        var memory = PsiControls.session(player).memory;
        var pos = event.getPos().immutable();
        if (!pos.equals(memory.last)) memory.first = PsionicAdaptations.rank(player, REPAIR) >= 2 ? memory.last : null;
        memory.last = pos;
        memory.face = event.getFace() == null ? Direction.UP : event.getFace();
        if (memory.first != null && memory.first.distManhattan(pos) > 15) memory.first = null;
        tell(player, "Block Broken: " + (memory.first == null ? "" : memory.first.toShortString() + " to ") + pos.toShortString());
    }

    void fire(ServerPlayer player, ItemStack cad, boolean line) {
        var state = PsiControls.session(player);
        if (last == null || state.casting || line && first == null) return;
        var bullet = PsiControls.selected(cad);
        var spell = PsiControls.context(player, cad, bullet);
        int cost = PsiControls.price(player, cad, bullet);
        if (spell == null || cost <= 0 || spell.cspell.actions.stream().noneMatch(action -> action.piece instanceof PieceSelectorBlockBroken)) {
            tell(player, "Select a paid Basic spell with a Block Broken selector.");
            return;
        }
        var data = PlayerDataHandler.get(player);
        var start = Vec3.atCenterOf(line ? first : last);
        var end = Vec3.atCenterOf(last);
        var delta = end.subtract(start);
        int steps = (int) Math.max(Math.abs(delta.y), Math.max(Math.abs(delta.x), Math.abs(delta.z)));
        int count = 0;
        state.casting = true;
        try {
            for (int step = 0; step <= steps; step++) {
                var point = start.lerp(end, (double) step / Math.max(steps, 1));
                var pos = BlockPos.containing(point);
                if (!PsionicAdaptations.permits(player, REPAIR, line ? 3 : 1, pos, true) || PsiAPI.getPlayerCAD(player) != cad
                        || !ItemStack.matches(PsiControls.selected(cad), bullet) || data.getAvailablePsi() + (long) ((ICAD) cad.getItem()).getStoredPsi(cad) < cost) break;
                if (ItemCAD.cast(player.level(), player, data, bullet, cad, 40, 0, 0, context -> {
                    context.castFrom = InteractionHand.OFF_HAND;
                    context.positionBroken = new BlockHitResult(point, face, pos, false);
                    context.customData.put("auram:prepared", true);
                }).isEmpty()) break;
                count++;
            }
        } finally {
            state.casting = false;
        }
        tell(player, count + " casts at " + cost + " Psi each.");
    }
}
