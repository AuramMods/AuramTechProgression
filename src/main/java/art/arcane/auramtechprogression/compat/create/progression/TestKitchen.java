package art.arcane.auramtechprogression.compat.create.progression;

import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.create.progression.CreationistAdaptations.Perk.MIX;
import static art.arcane.auramtechprogression.compat.create.progression.Railhead.tell;

public final class TestKitchen {
    private static final String KEY = "auram.kitchen";
    private static final Map<ServerPlayer, Selection> SELECTIONS = new WeakHashMap<>();

    public interface Mixer {
        Recipe<?> auram$nextRecipe();
    }

    private record Selection(BasinBlockEntity first, long expires) {}

    private TestKitchen() {}

    static void use(ServerPlayer player, BasinBlockEntity basin, int rank) {
        var item = player.getMainHandItem();
        var data = basin.getPersistentData();
        boolean owns = CreationistProgress.owner(basin) == player;
        if (item.is(Items.PAPER) && owns && data.contains(KEY)) {
            data.remove(KEY);
            basin.notifyChangeOfContents();
            basin.setChanged();
            SELECTIONS.remove(player);
            tell(player, "Recipe unlocked. Unlock the other Basins to reset a line.");
            return;
        }
        BlockPos pos = basin.getBlockPos().above(2);
        if (!Railhead.access(player, MIX, pos, false) || !(player.level().getBlockEntity(pos) instanceof MechanicalMixerBlockEntity mixer)) {
            tell(player, "Put a Mechanical Mixer two blocks above this Basin.");
            return;
        }
        if (item.is(Items.REDSTONE_TORCH)) {
            if (owns && rank >= 3 && data.contains(KEY)) teach(player, basin);
            else tell(player, "Lock your Basins first. Teaching a line needs Test Kitchen III.");
            return;
        }
        Recipe<?> recipe = ((Mixer) mixer).auram$nextRecipe();
        if (recipe == null) {
            tell(player, "No batch ready. Check ingredients, heat, output space and turn order.");
            return;
        }
        String name = recipe.getId().toString();
        if (item.is(Items.BOOK)) {
            ItemStack result = recipe.getResultItem(player.level().registryAccess());
            tell(player, "Next: " + name + (result.isEmpty() ? "" : " → " + result.getCount() + " × " + result.getHoverName().getString()));
            return;
        }
        if (!owns || rank < 2 || player.level().getRecipeManager().byKey(recipe.getId()).isEmpty()) {
            tell(player, "Locking a registered recipe needs your own Basin and Test Kitchen II.");
            return;
        }
        CompoundTag lock = new CompoundTag();
        lock.putString("Recipe", name);
        data.put(KEY, lock);
        var input = basin.inputInventory;
        for (int slot = 0; slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.isEmpty() || matches(recipe, stack)) continue;
            ItemStack returned = input.extractItem(slot, stack.getCount(), false);
            player.getInventory().placeItemBackInInventory(returned);
        }
        basin.setChanged();
        basin.notifyChangeOfContents();
        tell(player, "Locked to " + name + ". Sneak-use paper again to unlock.");
    }

    private static CompoundTag lock(BasinBlockEntity basin) {
        return basin.getPersistentData().getCompound(KEY);
    }

    private static void teach(ServerPlayer player, BasinBlockEntity next) {
        long now = player.level().getGameTime();
        var selection = SELECTIONS.get(player);
        if (selection == null || selection.expires < now || selection.first.isRemoved() || selection.first.getLevel() != player.level()) {
            if (lock(next).contains("First")) {
                tell(player, "Unlock this Basin before starting a new line.");
                return;
            }
            SELECTIONS.put(player, new Selection(next, now + 600));
            tell(player, "First step selected. Sneak-use the torch on the next Basin within 30s. Repeat here to finish.");
            return;
        }
        var first = selection.first;
        if (next == first) {
            SELECTIONS.remove(player);
            tell(player, "Turn order saved.");
            return;
        }
        var head = lock(first);
        long[] line = head.getLongArray("Line");
        if (line.length == 0) line = new long[]{first.getBlockPos().asLong()};
        if (line.length >= 8 || lock(next).contains("First") || !head.contains("Recipe") || CreationistProgress.owner(first) != player
                || !first.getBlockPos().closerThan(next.getBlockPos(), 16.01) || !Railhead.access(player, MIX, first.getBlockPos(), false)) {
            tell(player, "Use a new locked Basin within 16 blocks of the first. Maximum eight steps.");
            return;
        }
        long[] extended = Arrays.copyOf(line, line.length + 1);
        extended[line.length] = next.getBlockPos().asLong();
        head.putLongArray("Line", extended);
        head.putLong("First", extended[0]);
        lock(next).putLong("First", extended[0]);
        first.setChanged();
        next.setChanged();
        first.notifyChangeOfContents();
        next.notifyChangeOfContents();
        SELECTIONS.put(player, new Selection(first, now + 600));
        tell(player, "Added step " + extended.length + ". Each step runs one batch.");
    }

    private static boolean matches(Recipe<?> recipe, ItemStack stack) {
        return recipe.getIngredients().stream().anyMatch(ingredient -> ingredient.test(stack));
    }

    private static int rank(BasinBlockEntity basin) {
        var player = CreationistProgress.owner(basin);
        if (player == null || player.level() != basin.getLevel() || !Railhead.access(player, MIX, basin.getBlockPos(), false)) return 0;
        return CreationistAdaptations.rank(player, MIX);
    }

    public static boolean accepts(BasinBlockEntity basin, ItemStack stack) {
        if (!basin.getPersistentData().contains(KEY) || rank(basin) < 2) return true;
        var id = ResourceLocation.tryParse(lock(basin).getString("Recipe"));
        return id != null && basin.getLevel().getRecipeManager().byKey(id).filter(recipe -> matches(recipe, stack)).isPresent();
    }

    private static BasinBlockEntity first(BasinBlockEntity basin) {
        var pos = BlockPos.of(lock(basin).getLong("First"));
        var owner = CreationistProgress.owner(basin);
        if (owner == null || !pos.closerThan(basin.getBlockPos(), 16.01) || !Railhead.access(owner, MIX, pos, false)
                || !(owner.level().getBlockEntity(pos) instanceof BasinBlockEntity start) || CreationistProgress.owner(start) != owner) return null;
        return start;
    }

    public static boolean permits(BasinBlockEntity basin, Recipe<?> recipe) {
        if (!basin.getPersistentData().contains(KEY)) return true;
        int rank = rank(basin);
        if (rank < 2) return true;
        CompoundTag lock = lock(basin);
        if (!recipe.getId().toString().equals(lock.getString("Recipe"))) return false;
        if (rank < 3 || !lock.contains("First")) return true;
        var first = first(basin);
        if (first == null) return false;
        var head = lock(first);
        long[] line = head.getLongArray("Line");
        return line.length > 0 && line.length <= 8 && line[Math.floorMod(head.getInt("Step"), line.length)] == basin.getBlockPos().asLong();
    }

    public static void completed(BasinBlockEntity basin) {
        if (!lock(basin).contains("First") || rank(basin) < 3) return;
        var first = first(basin);
        if (first == null) return;
        var head = lock(first);
        long[] line = head.getLongArray("Line");
        if (line.length < 2 || line.length > 8) return;
        int step = Math.floorMod(head.getInt("Step") + 1, line.length);
        head.putInt("Step", step);
        first.setChanged();
        BlockPos next = BlockPos.of(line[step]);
        if (basin.getLevel().hasChunkAt(next) && basin.getLevel().getBlockEntity(next) instanceof BasinBlockEntity target) {
            target.notifyChangeOfContents();
        }
    }
}
