package art.arcane.auramtechprogression.compat.thermal;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public final class HeatReservoir {
    public static final int CAPACITY = 1600;
    private static final String KEY = "auram.stored_heat";

    private HeatReservoir() {}

    public static boolean accepts(ItemStack stack) {
        return stack.getCount() == 1 && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("thermal:fluid_reservoir");
    }

    public static int stored(ItemStack stack) {
        return stack.getTag() == null ? 0 : Math.min(CAPACITY, Math.max(0, stack.getTag().getInt(KEY)));
    }

    public static void set(ItemStack stack, int ticks) {
        if (ticks == 0) stack.removeTagKey(KEY);
        else stack.getOrCreateTag().putInt(KEY, ticks);
    }
}
