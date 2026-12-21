package art.arcane.auramtechprogression.compat.industrialforegoing.progression;

import art.arcane.auramtechprogression.compat.industrialforegoing.progression.IndustrialistAdaptations.Perk;
import art.arcane.auramtechprogression.mixin.industrialforegoing.progression.BiofuelAccess;
import com.buuz135.industrial.block.generator.tile.BioReactorTile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.LinkedHashMap;
import java.util.UUID;

final class FieldRefinery {
    private static final String CHARGE = "AuramBioCharge";
    private static final String CANISTER = "AuramCanister";

    static void preserveCharge(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem event) {
        var stack = event.getItemStack();
        if (stack.is(Items.BUCKET) && stack.hasTag() && stack.getTag().getInt(CHARGE) > 0) event.setCanceled(true);
    }

    static boolean tap(ServerPlayer player, BlockPos pos, Direction face) {
        int rank = FieldWorkshop.rank(player, Perk.BIOFUEL, pos);
        var can = player.getMainHandItem();
        if (rank == 0 || can.getCount() != 1) return false;
        var machine = player.level().getBlockEntity(pos);
        int charge = can.hasTag() ? can.getTag().getInt(CHARGE) : 0;
        if (charge > 0) {
            var off = player.getOffhandItem();
            var receiver = off.isEmpty() && rank >= 2 && machine != null ? machine.getCapability(ForgeCapabilities.ENERGY, face)
                    : off.getCapability(ForgeCapabilities.ENERGY);
            var energy = receiver.orElse(null);
            if (energy == null || !energy.canReceive()) return FieldWorkshop.say(player, "Choose a tool or energy input that accepts FE.");
            int sent = energy.receiveEnergy(charge, false);
            if (sent <= 0) return FieldWorkshop.say(player, "No room for power.");
            set(can, charge - sent);
            return FieldWorkshop.say(player, "Delivered " + sent + " FE.");
        }
        if (machine instanceof BioReactorTile reactor && IndustrialistProgress.owner(reactor) == player) {
            var tank = ((BiofuelAccess) reactor).auram$biofuel();
            if (tank.getFluidAmount() < 1000) return FieldWorkshop.say(player, "Collect 1,000 mB Biofuel first.");
            tank.drainForced(1000, FluidAction.EXECUTE);
            reactor.setChanged();
            set(can, 40000);
            return FieldWorkshop.say(player, "Packed 40,000 FE.");
        }
        if (rank < 3 || !player.level().getBlockState(pos).is(Blocks.CRAFTING_TABLE)) return false;
        var crops = new LinkedHashMap<Item, ItemStack>();
        ItemStack water = ItemStack.EMPTY;
        for (var stack : player.getInventory().items) {
            if (stack.is(Items.WATER_BUCKET)) water = stack;
            if (stack.is(Tags.Items.CROPS) && crops.size() < 3) crops.putIfAbsent(stack.getItem(), stack);
        }
        if (water.isEmpty() || crops.size() < 3) return FieldWorkshop.say(player, "Bring a water bucket and three different crops.");
        water.shrink(1);
        crops.values().forEach(stack -> stack.shrink(1));
        set(can, 15560);
        player.getInventory().placeItemBackInInventory(new ItemStack(Items.BUCKET));
        return FieldWorkshop.say(player, "Brewed 389 mB of Biofuel. Packed 15,560 FE.");
    }

    private static void set(ItemStack can, int charge) {
        if (charge <= 0) {
            can.removeTagKey(CHARGE);
            can.removeTagKey(CANISTER);
            can.resetHoverName();
        } else {
            if (!can.getOrCreateTag().hasUUID(CANISTER)) can.getOrCreateTag().putUUID(CANISTER, UUID.randomUUID());
            can.getOrCreateTag().putInt(CHARGE, charge);
            can.setHoverName(Component.literal("Biofuel canister: " + charge + " FE"));
        }
    }
}
