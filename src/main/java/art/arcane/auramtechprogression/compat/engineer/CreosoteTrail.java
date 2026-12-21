package art.arcane.auramtechprogression.compat.engineer;

import art.arcane.auramtechprogression.compat.engineer.EngineerAdaptations.Perk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

final class CreosoteTrail {
    private record Post(BlockPos pos, long expiry) {}
    private static final Map<ServerPlayer, CreosoteTrail> trails = new HashMap<>();
    private final ArrayList<Post> posts = new ArrayList<>();
    private final ServerLevel level;
    private long ignition;
    private boolean chase;

    private CreosoteTrail(ServerPlayer player) {
        level = player.serverLevel();
    }

    static boolean tap(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        if (!level.getBlockState(pos).is(BlockTags.FENCES) || !EngineerAdaptations.access(player, Perk.COKE, pos.above())) return false;
        int rank = FieldKit.rank(player, Perk.COKE, pos);
        if (rank == 0) return false;
        var trail = trails.get(player);
        if (trail != null && trail.level != level) {
            clear(player);
            trail = null;
        }
        if (player.getMainHandItem().is(Items.BRUSH)) {
            var fuel = player.getOffhandItem();
            if (!FieldKit.is(fuel, "creosote_bucket") || !level.isEmptyBlock(pos.above())) return false;
            trail = trails.computeIfAbsent(player, CreosoteTrail::new);
            if (trail.posts.size() >= 16 || trail.posts.stream().anyMatch(post -> post.pos.equals(pos)))
                return FieldKit.say(player, "Use a fresh post. One trail holds 16 fires.");
            var torch = Blocks.TORCH.defaultBlockState();
            var snapshot = BlockSnapshot.create(level.dimension(), level, pos.above());
            if (!torch.canSurvive(level, pos.above()) || !level.setBlock(pos.above(), torch, 2)) return false;
            if (ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP) || level.getBlockState(pos.above()) != torch
                    || player.getOffhandItem() != fuel || !FieldKit.is(fuel, "creosote_bucket")) {
                snapshot.restore(true, false);
                return false;
            }
            trail.posts.add(new Post(pos, level.getGameTime() + 6000));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BUCKET));
            trail.burn(pos, true);
            return FieldKit.say(player, "Post " + trail.posts.size() + " lit for five minutes.");
        }
        if (rank < 2 || trail == null || trail.posts.isEmpty()) return false;
        if (trail.posts.get(trail.posts.size() - 1).pos.equals(pos)) Collections.reverse(trail.posts);
        if (!trail.posts.get(0).pos.equals(pos)) return FieldKit.say(player, "Light the first or last post.");
        trail.ignition = level.getGameTime();
        trail.chase = rank >= 3 && player.getOffhandItem().is(Items.COMPASS);
        return FieldKit.say(player, trail.chase ? "The fires will lead the way in rain or thunder." : "Fuse lit.");
    }

    private void burn(BlockPos pos, boolean flare) {
        level.sendParticles(ParticleTypes.FLAME, pos.getX() + .5, pos.getY() + 1.55, pos.getZ() + .5, flare ? 18 : 3, .09, .15, .09, .01);
        level.sendParticles(flare ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE,
                pos.getX() + .5, pos.getY() + 1.8, pos.getZ() + .5, flare ? 5 : 1, .08, .1, .08, .02);
    }

    static void tick(ServerPlayer player) {
        var trail = trails.get(player);
        if (trail == null) return;
        int rank = EngineerAdaptations.benefit(player, Perk.COKE);
        if (trail.level != player.level() || rank == 0) {
            clear(player);
            return;
        }
        long now = trail.level.getGameTime();
        trail.posts.removeIf(post -> post.expiry <= now || trail.level.hasChunkAt(post.pos)
                && (!trail.level.getBlockState(post.pos).is(BlockTags.FENCES) || !trail.level.getBlockState(post.pos.above()).is(Blocks.TORCH)));
        if (trail.posts.isEmpty()) {
            clear(player);
            return;
        }
        long head = (now - trail.ignition) / 10;
        if (rank >= 3 && trail.chase && trail.level.isRaining()) head %= trail.posts.size() + 2;
        for (int index = 0; index < trail.posts.size(); index++) {
            var pos = trail.posts.get(index).pos;
            if (EngineerAdaptations.access(player, Perk.COKE, pos))
                trail.burn(pos, rank >= 2 && trail.ignition > 0 && head == index);
        }
    }

    static void clear(ServerPlayer player) {
        trails.remove(player);
    }
}
