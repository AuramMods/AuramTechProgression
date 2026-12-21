package art.arcane.auramtechprogression.compat.forging;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import slimeknights.tconstruct.library.modifiers.hook.build.ModifierRemovalHook;
import slimeknights.tconstruct.library.tools.definition.module.material.ToolPartsHook;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.library.tools.part.IToolPart;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static art.arcane.auramtechprogression.compat.field.FieldActions.tell;
import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.*;
import static art.arcane.auramtechprogression.compat.forging.ForgingAdaptations.Perk.PATCH;

final class FieldParts {
    static final String SPARE = "auram.spareHead";

    private static Map<Integer, ItemStack> kit(ServerPlayer player, List<IToolPart> parts) {
        Map<Integer, ItemStack> kit = new LinkedHashMap<>();
        for (var part : parts) {
            for (int slot = 0; slot < 9; slot++) {
                var candidate = player.getInventory().getItem(slot);
                if (!kit.containsKey(slot) && candidate.is(part.asItem()) && candidate.getCount() == 1) {
                    kit.put(slot, candidate);
                    break;
                }
            }
        }
        return kit;
    }

    static void swap(ServerPlayer player, boolean full) {
        var stack = player.getMainHandItem();
        var held = player.getOffhandItem();
        boolean flip = !full && (held.isEmpty() || player.isShiftKeyDown());
        if (!permits(player, PATCH, full ? 3 : flip ? 2 : 1, player.blockPosition(), true) || stack.getCount() != 1) return;
        var original = ToolStack.from(stack);
        var parts = ToolPartsHook.parts(original.getDefinition());
        if (parts.isEmpty() || original.isBroken() || parts.size() != original.getMaterials().getList().size()) return;
        var spare = ItemStack.of(stack.getOrCreateTag().getCompound(SPARE));
        if (flip && !held.isEmpty() && !spare.isEmpty()) { tell(player, "A spare is already mounted. Empty your offhand to flip it."); return; }
        var inputs = full ? kit(player, parts) : Map.of(-1, held.isEmpty() ? spare : held);
        if (inputs.size() != (full ? parts.size() : 1)) { tell(player, "Put one matching part in each hotbar slot."); return; }
        var changed = original.copy();
        var outputs = new LinkedHashMap<Integer, ItemStack>();
        int index = 0;
        for (var entry : inputs.entrySet()) {
            var candidate = entry.getValue();
            var part = parts.get(index);
            if (!candidate.is(part.asItem()) || candidate.getCount() != 1) { tell(player, "Hold one matching head."); return; }
            var material = part.getMaterial(candidate);
            var previous = original.getMaterial(index).getVariant();
            if (!part.canUseMaterial(material.getId()) || !part.canUseMaterial(previous.getId())
                    || !ItemStack.isSameItemSameTags(candidate, part.withMaterial(material))) return;
            changed.replaceMaterial(index++, material);
            outputs.put(entry.getKey(), part.withMaterial(previous));
        }
        changed.setDamage(original.getDamage());
        if (changed.isBroken() || changed.tryValidate() != null || ModifierRemovalHook.onRemoved(original, changed) != null) {
            tell(player, "These parts cannot support the tool's wear or modifiers.");
            return;
        }
        var result = changed.createStack();
        if (full) outputs.forEach((slot, part) -> player.getInventory().setItem(slot, part));
        else if (flip) {
            result.getOrCreateTag().put(SPARE, outputs.get(-1).serializeNBT());
            if (!held.isEmpty()) held.shrink(1);
        } else player.setItemInHand(InteractionHand.OFF_HAND, outputs.get(-1));
        player.setItemInHand(InteractionHand.MAIN_HAND, result);
        tell(player, full ? "Set fitted." : "Head fitted.");
    }
}
