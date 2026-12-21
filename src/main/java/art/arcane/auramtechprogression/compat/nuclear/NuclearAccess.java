package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.adapt.api.AdaptApi;
import art.arcane.adapt.platform.value.Loc;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations.Perk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.fml.ModList;

final class NuclearAccess {
    private NuclearAccess() {}

    static BlockPos target(ServerPlayer player) {
        if (player.pick(5, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && player.canReach(hit.getBlockPos(), 0) && player.level().hasChunkAt(hit.getBlockPos())) return hit.getBlockPos();
        return null;
    }

    static boolean allows(ServerPlayer player, Perk perk, BlockPos pos, boolean edit) {
        var level = player.serverLevel();
        if (pos == null || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(player, pos) || edit && !player.mayBuild()) return false;
        if (ModList.get().isLoaded("ftbchunks") && !Claims.allows(player, pos, edit)) return false;
        var profile = AuramAdapt.profile(player);
        if (profile == null) return false;
        var actor = profile.player();
        return AdaptApi.content().adaptation(perk.id).map(adaptation -> adaptation.canInteract(actor,
                new Loc(actor.world(), pos.getX(), pos.getY(), pos.getZ()))).orElse(false);
    }

    private static final class Claims {
        static boolean allows(ServerPlayer player, BlockPos pos, boolean edit) {
            var api = FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND,
                    pos, edit ? Protection.EDIT_BLOCK : Protection.INTERACT_BLOCK, null);
        }
    }
}
