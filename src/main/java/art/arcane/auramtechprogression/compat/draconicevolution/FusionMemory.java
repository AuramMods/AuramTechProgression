package art.arcane.auramtechprogression.compat.draconicevolution;

import com.brandon3055.draconicevolution.DEConfig;
import com.brandon3055.draconicevolution.api.crafting.IFusionRecipe;
import com.brandon3055.draconicevolution.api.crafting.IngredientStack;
import com.brandon3055.draconicevolution.blocks.tileentity.TileFusionCraftingCore;
import com.brandon3055.draconicevolution.blocks.tileentity.TileFusionCraftingInjector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations.*;

public final class FusionMemory {
    private record Slot(BlockPos offset, ItemStack stack) {}
    private record Job(ResourceLocation recipe, ItemStack catalyst, List<Slot> slots) {}
    private static final Map<TileFusionCraftingCore, FusionMemory> running = new WeakHashMap<>();
    private final Job[] jobs = new Job[2];
    private int selected;
    private WeakReference<TileFusionCraftingCore> pending;
    private long expires;
    private boolean ready;

    String use(ServerPlayer player, TileFusionCraftingCore core, int rank) {
        ItemStack tool = player.getMainHandItem();
        if (pending != null) {
            if (!tool.is(Items.CLOCK)) return "Tap with a clock to cancel the next job first.";
            cancel();
            return "Next job canceled. The current fusion can finish.";
        }
        if (tool.is(Items.STICK)) {
            selected ^= 1;
            return "Selected layout " + (selected + 1) + ".";
        }
        if (!safe(player, core)) return "Check access and loaded injectors.";
        if (tool.is(Items.PAPER)) {
            IFusionRecipe recipe = core.getActiveRecipe();
            if (recipe == null || !recipe.matches(core, player.level())) return "Set up a matching fusion first.";
            List<Slot> slots = new ArrayList<>();
            for (var injector : core.getInjectors()) {
                if (injector.getInjectorStack().isEmpty()) continue;
                BlockPos pos = ((TileFusionCraftingInjector) injector).getBlockPos();
                slots.add(new Slot(pos.subtract(core.getBlockPos()), injector.getInjectorStack().copyWithCount(1)));
            }
            int count = recipe.getCatalyst() instanceof IngredientStack stack ? stack.getCount() : 1;
            jobs[selected] = new Job(recipe.getId(), core.getCatalystStack().copyWithCount(count), slots);
            return "Saved layout " + (selected + 1) + " with " + slots.size() + " injectors.";
        }
        Job job = jobs[selected];
        if (job == null) return "Tap with paper to save this layout first.";
        if (tool.is(Items.TORCH)) {
            for (Slot slot : job.slots) {
                BlockPos pos = core.getBlockPos().offset(slot.offset);
                if (!access(player, Perk.FUSION, pos)) continue;
                player.serverLevel().sendParticles(player, ParticleTypes.END_ROD, false, pos.getX() + .5,
                        pos.getY() + 1, pos.getZ() + .5, 14, .15, .25, .15, .02);
                player.sendSystemMessage(Component.literal(pos.toShortString() + ": ").append(slot.stack.getHoverName()));
            }
            return "Core: " + job.catalyst.getCount() + " " + job.catalyst.getHoverName().getString();
        }
        boolean queue = tool.is(Items.CLOCK);
        if (rank < (queue ? 3 : 2)) return "Learn the next Fusion Memory rank first.";
        if (queue && jobs[selected ^ 1] == null) return "Save a second layout first.";
        if (running.containsKey(core)) return "This core already has a queue.";
        String failure = fill(player, core, job);
        if (failure != null) return failure;
        if (!queue) return "Injectors filled. Start the fusion when ready.";
        core.startCraft();
        if (!core.isCrafting()) return "Check the core. Ingredients are in place.";
        pending = new WeakReference<>(core);
        running.put(core, this);
        expires = player.level().getGameTime() + 12000;
        return "Two fusions queued. Stay within 16 blocks and take the first result.";
    }

    private boolean safe(ServerPlayer player, TileFusionCraftingCore core) {
        BlockPos center = core.getBlockPos();
        int range = DEConfig.fusionInjectorRange;
        if (core.isRemoved() || core.getLevel() != player.level() || !player.blockPosition().closerThan(center, 16)
                || !access(player, Perk.FUSION, center) || !player.level().hasChunksAt(center.offset(-range, 0, -range),
                center.offset(range, 0, range))) return false;
        for (var injector : core.getInjectors()) {
            if (!(injector instanceof TileFusionCraftingInjector tile) || !tile.validate()
                    || !access(player, Perk.FUSION, tile.getBlockPos()) || tile.getCore() != core) return false;
        }
        return true;
    }

    private String fill(ServerPlayer player, TileFusionCraftingCore core, Job job) {
        if (core.isCrafting() || !core.getOutputStack().isEmpty() || !core.getCatalystStack().isEmpty()) return "Empty the core first.";
        if (!(player.level().getRecipeManager().byKey(job.recipe).orElse(null) instanceof IFusionRecipe recipe)) return "Recipe unavailable.";
        List<TileFusionCraftingInjector> free = new ArrayList<>();
        for (var injector : core.getInjectors()) {
            if (!injector.getInjectorStack().isEmpty()) return "Empty the injectors first.";
            if (injector.getInjectorTier().index >= recipe.getRecipeTier().index) free.add((TileFusionCraftingInjector) injector);
        }
        if (free.size() < job.slots.size()) return "Need " + job.slots.size() + " injectors of at least tier " + (1 + recipe.getRecipeTier().index) + ".";
        record Transfer(TileFusionCraftingInjector injector, int from) {}
        List<Transfer> route = new ArrayList<>();
        var inventory = player.getInventory();
        int[] needed = new int[inventory.items.size()];
        int[] catalyst = new int[job.catalyst.getCount()];
        for (int index = 0; index < catalyst.length; index++) {
            catalyst[index] = reserveOne(inventory.items, job.catalyst, needed);
            if (catalyst[index] < 0) return "Missing the catalyst.";
        }
        for (Slot slot : job.slots) {
            BlockPos pos = core.getBlockPos().offset(slot.offset);
            var next = free.stream().filter(tile -> tile.getBlockPos().equals(pos)).findFirst().orElse(free.get(0));
            int from = reserveOne(inventory.items, slot.stack, needed);
            if (from < 0) return "Missing " + slot.stack.getHoverName().getString() + ".";
            route.add(new Transfer(next, from));
            free.remove(next);
        }
        ItemStack paid = ItemStack.EMPTY;
        for (int from : catalyst) {
            var part = inventory.removeItem(from, 1);
            if (paid.isEmpty()) paid = part;
            else paid.grow(part.getCount());
        }
        for (var move : route) move.injector().setInjectorStack(inventory.removeItem(move.from(), 1));
        core.setCatalystStack(paid);
        inventory.setChanged();
        return core.getActiveRecipe() == recipe ? null : "Recipe changed. Check the ingredients in the core and injectors.";
    }

    private static int reserveOne(List<ItemStack> items, ItemStack wanted, int[] needed) {
        for (int index = 0; index < items.size(); index++) {
            ItemStack stack = items.get(index);
            if (stack.getCount() <= needed[index] || !ItemStack.isSameItemSameTags(stack, wanted)) continue;
            needed[index]++;
            return index;
        }
        return -1;
    }

    public static void finished(TileFusionCraftingCore core) {
        FusionMemory memory = running.get(core);
        if (memory != null) memory.ready = true;
    }

    void cancel() {
        if (pending != null) running.remove(pending.get(), this);
        pending = null;
        ready = false;
    }

    void tick(ServerPlayer player) {
        if (pending == null) return;
        var core = pending.get();
        if (core == null || player.level().getGameTime() >= expires || benefit(player, Perk.FUSION) < 3
                || !safe(player, core) || (!ready && !core.isCrafting())) {
            cancel();
            player.sendSystemMessage(Component.literal("Fusion queue stopped."));
        } else if (ready && core.getOutputStack().isEmpty()) {
            cancel();
            selected ^= 1;
            String failure = fill(player, core, jobs[selected]);
            if (failure == null) core.startCraft();
            player.sendSystemMessage(Component.literal(failure != null ? failure : core.isCrafting() ? "Second fusion started." : "Check the core."));
        }
    }
}
