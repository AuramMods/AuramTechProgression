package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import com.buuz135.industrial.item.MobImprisonmentToolItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

import java.util.HashMap;
import java.util.Map;

public final class RescueCapsule {
    private static final Map<ServerPlayer, BarrelBlockEntity> pens = new HashMap<>();
    private static final String OWNER = "AuramRescue";

    static boolean tap(ServerPlayer player, BlockPos pos) {
        if (!(player.level().getBlockEntity(pos) instanceof BarrelBlockEntity barrel) || !barrel.canOpen(player)
                || FieldWorkshop.rank(player, Perk.CHAMBER, pos) < 2
                || ((MobImprisonmentToolItem) player.getMainHandItem().getItem()).containsEntity(player.getMainHandItem())) return false;
        if (pens.remove(player, barrel)) return FieldWorkshop.say(player, "Recovery pen unlinked.");
        pens.put(player, barrel);
        return FieldWorkshop.say(player, "Pen linked. Leave slot one free and feed wheat in slot two.");
    }

    public static void captured(ServerPlayer player, Animal animal, InteractionHand hand, ItemStack stack) {
        if (!player.isSecondaryUseActive() || animal.getHealth() >= animal.getMaxHealth() || !stack.hasTag()
                || player.getItemInHand(hand) != stack || FieldWorkshop.rank(player, Perk.CHAMBER, animal.blockPosition()) == 0) return;
        var tag = stack.getTag();
        tag.putShort("Fire", (short) 0);
        tag.putFloat("FallDistance", 0);
        tag.putShort("Air", (short) animal.getMaxAirSupply());
        tag.putFloat("Health", Math.min(animal.getMaxHealth(), animal.getHealth() + 2));
        tag.putUUID(OWNER, player.getUUID());
        tag.putFloat("AuramRecoveryGoal", animal.getMaxHealth());
        var pen = pens.get(player);
        if (pen != null && valid(player, pen) && pen.getItem(0).isEmpty()) {
            player.setItemInHand(hand, ItemStack.EMPTY);
            pen.setItem(0, stack);
            FieldWorkshop.say(player, "Patient sent to your recovery pen.");
        } else FieldWorkshop.say(player, "Animal stabilized in your tool.");
    }

    private static boolean valid(ServerPlayer player, BarrelBlockEntity pen) {
        return pen.getLevel() == player.level() && !pen.isRemoved() && FieldWorkshop.rank(player, Perk.CHAMBER, pen.getBlockPos()) >= 2
                && player.level().getBlockEntity(pen.getBlockPos()) == pen && pen.canOpen(player);
    }

    static void tick(ServerPlayer player) {
        var pen = pens.get(player);
        if (pen == null) return;
        if (!valid(player, pen)) {
            clear(player);
            return;
        }
        var stack = pen.getItem(0);
        var tag = stack.getTag();
        if (!(stack.getItem() instanceof MobImprisonmentToolItem tool) || !tool.containsEntity(stack) || !tag.hasUUID(OWNER)
                || !tag.getUUID(OWNER).equals(player.getUUID()) || IndustrialistAdaptations.benefit(player, Perk.CHAMBER) < 3) return;
        float goal = tag.getFloat("AuramRecoveryGoal");
        if (tag.getFloat("Health") < goal && pen.getItem(1).is(Items.WHEAT)) {
            pen.removeItem(1, 1);
            tag.putFloat("Health", Math.min(goal, tag.getFloat("Health") + 4));
            pen.setChanged();
        }
        if (tag.getFloat("Health") >= goal && player.getInventory().getFreeSlot() >= 0) {
            player.getInventory().placeItemBackInInventory(pen.removeItem(0, 1));
            FieldWorkshop.say(player, "Recovered. Your tool is back in your pack.");
        }
    }

    static void clear(ServerPlayer player) {
        pens.remove(player);
    }
}
