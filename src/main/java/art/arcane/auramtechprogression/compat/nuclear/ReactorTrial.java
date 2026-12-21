package art.arcane.auramtechprogression.compat.nuclear;

import nc.init.NCFission;
import nc.init.NCPebbleFission;
import nc.init.NCSaltFission;
import nc.multiblock.Cuboid;
import nc.multiblock.fission.FissionFuelCell;
import nc.multiblock.fission.FissionPartBlock.Role;
import nc.multiblock.fission.SaltVessel;
import nc.multiblock.fission.SolidFissionController;
import nc.recipe.SaltFissionRecipe;
import nc.recipe.SolidFissionRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

import java.lang.reflect.Constructor;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class ReactorTrial {
    private static final ThreadLocal<ReactorTrial> ACTIVE = new ThreadLocal<>();
    private final ServerLevel level;
    private final Cuboid bounds;
    private final Sample sample;
    private final Set<BlockPos> paths = new LinkedHashSet<>();

    record Sample(ResourceLocation id, Object preview, int intrinsicFlux) {}
    record Report(ResourceLocation fuel, long heat, long cooling, int active, Set<BlockPos> paths, Set<BlockPos> gaps) {}

    private ReactorTrial(ServerLevel level, Cuboid bounds, Sample sample) {
        this.level = level;
        this.bounds = bounds;
        this.sample = sample;
    }

    private static Object read(Object value, String name) throws ReflectiveOperationException {
        var field = value.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(value);
    }

    private static Constructor<?> constructor(Class<?> type, Class<?>... arguments) throws ReflectiveOperationException {
        var constructor = type.getDeclaredConstructor(arguments);
        constructor.setAccessible(true);
        return constructor;
    }

    private static Sample sample(ServerLevel level, Role role, ItemStack chosen) throws ReflectiveOperationException {
        var recipes = level.getRecipeManager();
        if (role == Role.SALT_CONTROLLER) {
            var fluid = FluidUtil.getFluidContained(chosen).orElse(FluidStack.EMPTY);
            var recipe = recipes.getAllRecipesFor(NCSaltFission.FUEL_TYPE.get()).stream()
                    .filter(entry -> chosen.isEmpty() ? !entry.fuel().alternatives().isEmpty() : entry.fuel().accepts(fluid))
                    .min(Comparator.comparing(SaltFissionRecipe::selfPriming).reversed().thenComparing(SaltFissionRecipe::id)).orElse(null);
            if (recipe == null) return null;
            var preview = constructor(Class.forName(SaltVessel.class.getName() + "$FuelPreview"), SaltFissionRecipe.class,
                    FluidStack.class, ResourceLocation.class).newInstance(recipe, recipe.fuel().alternatives().get(0).copy(), null);
            return new Sample(recipe.id(), preview, recipe.intrinsicFlux());
        }
        var type = role == Role.PEBBLE_CONTROLLER ? NCPebbleFission.FUEL_TYPE : NCFission.FUEL_TYPE;
        var recipe = recipes.getAllRecipesFor(type.get()).stream()
                .filter(entry -> chosen.isEmpty() ? !entry.fuel().alternatives().isEmpty() : entry.fuel().accepts(chosen))
                .min(Comparator.comparing(SolidFissionRecipe::selfPriming).reversed().thenComparing(SolidFissionRecipe::id)).orElse(null);
        if (recipe == null) return null;
        var fuel = chosen.isEmpty() ? recipe.fuel().alternatives().get(0) : chosen;
        var preview = constructor(Class.forName(FissionFuelCell.class.getName() + "$FuelPreview"), SolidFissionRecipe.class,
                ItemStack.class).newInstance(recipe, fuel.copy());
        return new Sample(recipe.id(), preview, recipe.intrinsicFlux());
    }

    public static Object preview(Object entity) {
        var trial = ACTIVE.get();
        if (trial == null || !(entity instanceof BlockEntity part) || part.getLevel() != trial.level
                || !trial.bounds.contains(part.getBlockPos())) return null;
        return trial.sample.preview();
    }

    public static void trace(ServerLevel level, Object line) {
        var trial = ACTIVE.get();
        if (trial == null || trial.level != level) return;
        try {
            var origin = (BlockPos) read(line, "origin");
            var direction = (Direction) read(line, "direction");
            int length = (int) read(line, "moderators") + 1;
            for (int step = 0; step <= length; step++) trial.paths.add(origin.relative(direction, step));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot read NuclearCraft neutron line", error);
        }
    }

    static Report simulate(ServerLevel level, SolidFissionController controller, Role role, ItemStack chosen)
            throws ReflectiveOperationException {
        var sample = sample(level, role, chosen);
        if (sample == null || ACTIVE.get() != null) return null;
        var trial = new ReactorTrial(level, controller.computerBounds(), sample);
        var layout = read(controller, "layout");
        var coreType = read(controller, "core").getClass();
        var core = constructor(coreType, layout.getClass()).newInstance(layout);
        var predict = coreType.getDeclaredMethod("predict", ServerLevel.class, java.util.Map.class,
                SolidFissionController.class.getDeclaredField("gasCooling").getType(),
                SolidFissionController.class.getDeclaredField("saltFuel").getType(),
                SolidFissionController.class.getDeclaredField("saltCooling").getType(),
                Class.forName("nc.multiblock.fission.FissionDecaySettings"));
        predict.setAccessible(true);
        ACTIVE.set(trial);
        try {
            predict.invoke(core, level, new HashMap<>(), read(controller, "gasCooling"), read(controller, "saltFuel"),
                    read(controller, "saltCooling"), null);
        } finally {
            ACTIVE.remove();
        }
        var stats = read(core, "heatStats");
        var burning = (Set<?>) read(core, "runningCells");
        if (sample.intrinsicFlux() > 0) {
            for (var value : burning) {
                var cell = (BlockPos) value;
                for (var direction : Direction.values()) {
                    if (burning.contains(cell.relative(direction))) trial.paths.add(cell);
                }
            }
        }
        var cooling = (Set<?>) read(core, "activeCoolingParts");
        var gaps = new LinkedHashSet<BlockPos>();
        for (var sink : (List<?>) read(layout, "sinks")) if (!cooling.contains(sink)) gaps.add((BlockPos) sink);
        for (var cluster : (List<?>) read(core, "clusterStats")) {
            if ((long) read(cluster, "heating") <= (long) read(cluster, "cooling")) continue;
            for (var part : (List<?>) read(cluster, "positions")) if (burning.contains(part)) gaps.add((BlockPos) part);
        }
        return new Report(sample.id(), (long) read(stats, "heating"), (long) read(stats, "cooling"), burning.size(), trial.paths, gaps);
    }
}
