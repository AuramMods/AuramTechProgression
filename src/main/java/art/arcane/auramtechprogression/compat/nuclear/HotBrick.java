package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.AdaptActions.Offer;
import art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations.Perk;
import art.arcane.auramtechprogression.mixin.nuclear.FurnaceHeatAccess;
import nc.init.NCProcessorAvailability;
import nc.processor.NuclearFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

final class HotBrick {
    private static final String BURN = "auram:burn";
    private static final String SERIAL = "auram:heat_brick";
    private static final int SMELT = 10;
    private static final Map<ServerPlayer, Integer> WARM = new WeakHashMap<>();

    private HotBrick() {}

    static void install() {
        AdaptActions.register("nuclear:brick", player -> use(player, false), (player, phase) -> {
            use(player, true);
            return false;
        });
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(HotBrick::tick);
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> WARM.remove(event.getEntity()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> WARM.remove(event.getEntity()));
    }

    private static Offer use(ServerPlayer player, boolean commit) {
        var brick = player.getMainHandItem();
        if (!brick.is(Items.BRICK) || player.isUsingItem() || !NCProcessorAvailability.nuclearFurnaceEnabled()) return null;
        int rank = NuclearAdaptations.rank(player, Perk.FURNACE);
        if (rank == 0) return null;
        int stored = !brick.hasTag() ? 0 : brick.getTag().getInt(BURN);
        if (brick.hasTag() && (brick.getCount() != 1 || !brick.getTag().hasUUID(SERIAL) || stored < 1)) return null;
        BlockPos target = NuclearAccess.target(player);
        if (target != null && player.level().getBlockEntity(target) instanceof NuclearFurnaceBlockEntity furnace) {
            if (!NuclearAccess.allows(player, Perk.FURNACE, target, true) || !furnace.stillValid(player)
                    || !LockCode.fromTag(furnace.saveWithoutMetadata()).unlocksWith(brick)) return null;
            var heat = ((FurnaceHeatAccess) (Object) furnace).auram$heat();
            int burn = heat.get(0);
            if (stored == 0 && burn <= 0) return new Offer("Light the Nuclear Furnace first", false);
            if (stored > 0 && burn > 0) return new Offer("Return heat to a cold Nuclear Furnace", false);
            int empty = player.getInventory().getFreeSlot();
            if (brick.getCount() > 1 && empty < 0) return new Offer("Free a slot for the spare bricks", false);
            if (commit) {
                if (brick.getCount() > 1) player.getInventory().setItem(empty, brick.split(brick.getCount() - 1));
                heat.set(0, stored);
                heat.set(1, stored);
                NuclearWorkshop.invalidate(furnace);
                furnace.setChanged();
                setHeat(brick, burn);
                player.level().setBlockAndUpdate(target, furnace.getBlockState().setValue(BlockStateProperties.LIT, stored > 0));
            }
            return new Offer(stored > 0 ? "Return " + stored + " burn ticks" : "Bank the remaining burn", true);
        }
        if (stored == 0 || rank < 2) return null;
        if (!player.getOffhandItem().isEmpty()) return smelt(player, brick, stored, commit);
        if (rank < 3 || WARM.containsKey(player) || !NuclearAccess.allows(player, Perk.FURNACE, player.blockPosition(), false)) return null;
        if (commit) {
            brick.shrink(1);
            WARM.put(player, player.tickCount + 200);
            thaw(player);
            player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1, 1);
        }
        return new Offer("Crack the brick and spend all heat to thaw the path", true);
    }

    private static void setHeat(ItemStack brick, int ticks) {
        if (ticks <= 0) {
            brick.setTag(null);
            return;
        }
        var tag = brick.getOrCreateTag();
        if (!tag.hasUUID(SERIAL)) tag.putUUID(SERIAL, UUID.randomUUID());
        tag.putInt(BURN, ticks);
        brick.setHoverName(Component.literal("Hot Brick: " + ticks + " burn ticks"));
    }

    private static Offer smelt(ServerPlayer player, ItemStack brick, int stored, boolean commit) {
        var input = player.getOffhandItem();
        var level = player.serverLevel();
        if (stored < SMELT) return new Offer("Need 10 burn ticks to smelt", false);
        var inventory = new SimpleContainer(input.copyWithCount(1), ItemStack.EMPTY, ItemStack.EMPTY);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, inventory, level).orElse(null);
        if (recipe == null) return null;
        var result = recipe.assemble(inventory, level.registryAccess());
        if (result.isEmpty() || !result.isItemEnabled(level.enabledFeatures())) return null;
        int count = Math.min(Math.min(64, input.getCount()), Math.min(stored / SMELT, result.getMaxStackSize() / result.getCount()));
        if (count < 1) return null;
        int slot = count == input.getCount() ? -1 : player.getInventory().getFreeSlot();
        if (count < input.getCount() && slot < 0) return new Offer("Free a slot for the smelted items", false);
        if (commit) {
            result.setCount(count * result.getCount());
            setHeat(brick, stored - count * SMELT);
            input.shrink(count);
            if (slot < 0) player.setItemInHand(InteractionHand.OFF_HAND, result);
            else player.getInventory().setItem(slot, result);
            level.playSound(null, player.blockPosition(), SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.PLAYERS, 1, 1);
        }
        return new Offer("Smelt " + count + " for " + count * SMELT + " burn ticks", true);
    }

    private static void thaw(ServerPlayer player) {
        var level = player.serverLevel();
        var direction = player.getDirection();
        for (int distance = 1; distance <= 8; distance++) {
            BlockPos feet = player.blockPosition().relative(direction, distance);
            if (!level.hasChunkAt(feet) || !level.isInWorldBounds(feet.below())) break;
            var step = level.getBlockState(feet);
            if (!step.is(Blocks.SNOW) && !step.is(Blocks.POWDER_SNOW) && !step.getCollisionShape(level, feet).isEmpty()) break;
            for (BlockPos pos : new BlockPos[]{feet, feet.below()}) {
                var state = level.getBlockState(pos);
                boolean ice = state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE);
                if (!ice && !state.is(Blocks.SNOW) && !state.is(Blocks.POWDER_SNOW)) continue;
                if (!NuclearAccess.allows(player, Perk.FURNACE, pos, true)
                        || MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player))
                        || level.getBlockState(pos) != state) return;
                level.setBlockAndUpdate(pos, (ice && !level.dimensionType().ultraWarm() ? Blocks.WATER : Blocks.AIR).defaultBlockState());
                level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.2, 0.1, 0.2, 0.03);
            }
        }
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var until = WARM.get(player);
        if (until == null) return;
        if (!player.isAlive() || player.tickCount >= until || NuclearAdaptations.rank(player, Perk.FURNACE) < 3) {
            WARM.remove(player);
            return;
        }
        var level = player.serverLevel();
        for (var snowball : level.getEntitiesOfClass(Snowball.class, player.getBoundingBox().inflate(3))) {
            if (snowball.getDeltaMovement().dot(player.getBoundingBox().getCenter().subtract(snowball.position())) <= 0
                    || !player.hasLineOfSight(snowball) || !NuclearAccess.allows(player, Perk.FURNACE, snowball.blockPosition(), false)) continue;
            level.sendParticles(ParticleTypes.CLOUD, snowball.getX(), snowball.getY(), snowball.getZ(), 4, 0.1, 0.1, 0.1, 0.02);
            snowball.discard();
        }
    }
}
