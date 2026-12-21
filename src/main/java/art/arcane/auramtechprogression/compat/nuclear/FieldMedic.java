package art.arcane.auramtechprogression.compat.nuclear;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auramprogression.visibility.AdaptActions;
import art.arcane.auramprogression.visibility.AdaptActions.Offer;
import art.arcane.auramtechprogression.compat.nuclear.NuclearAdaptations.Perk;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import nc.radiation.PlayerRadiation;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

public final class FieldMedic {
    private static final String POST = "auram:medic";
    private static final String INJECTOR = "auram:injector";
    private static final String CARTRIDGE = "auram:cartridge";
    private static final String LIMIT = "auram:inject_at";
    private static final Set<UUID> ASSISTED = new HashSet<>();
    private static final Map<ServerPlayer, Invitation> OFFERS = new WeakHashMap<>();
    private record Invitation(WeakReference<ServerPlayer> medic, ItemStack dose, int expires) {}

    private FieldMedic() {}

    static void install() {
        MinecraftForge.EVENT_BUS.addListener(FieldMedic::commands);
        MinecraftForge.EVENT_BUS.addListener(FieldMedic::tick);
        AdaptActions.register("nuclear:offer", FieldMedic::offer, (player, phase) -> {
            var patient = companion(player);
            if (patient != null && offer(player) != null) {
                OFFERS.put(patient, new Invitation(new WeakReference<>(player), player.getMainHandItem(), patient.tickCount + 200));
                patient.sendSystemMessage(Component.literal(player.getScoreboardName() + " offers RadAway. Empty your hand and press Adapt action within 10 seconds to accept."));
            }
            return false;
        });
        AdaptActions.register("nuclear:accept", player -> {
            var medic = pending(player);
            if (medic == null) return null;
            boolean exposed = PlayerRadiation.dose(player) > 0;
            return new Offer(exposed ? "Accept RadAway from " + medic.getScoreboardName() : "No dose to treat", exposed);
        }, (patient, phase) -> {
            var medic = pending(patient);
            if (medic != null && treat(patient, medic.getMainHandItem())) OFFERS.remove(patient);
            return false;
        });
        AdaptActions.register("nuclear:injector", player -> {
            var stack = player.getMainHandItem();
            if (loaded(stack)) return new Offer("Unload injector (" + stack.getTag().getDouble(LIMIT) + " rad)", true);
            if (!dose(stack) || rank(player) < 2) return null;
            return new Offer("Load 1 RadAway at 100 rad or /fieldmedic load <rads>", space(player, stack));
        }, (player, phase) -> {
            var stack = player.getMainHandItem();
            if (loaded(stack)) {
                stack.removeTagKey(INJECTOR);
                stack.removeTagKey(CARTRIDGE);
                stack.removeTagKey(LIMIT);
            } else load(player, 100);
            return false;
        });
        AdaptActions.register("nuclear:post", player -> post(player, false), (player, phase) -> {
            post(player, true);
            return false;
        });
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("fieldmedic").then(Commands.literal("load")
                .then(Commands.argument("rads", DoubleArgumentType.doubleArg(0.001, 1_000_000_000))
                        .executes(context -> load(context.getSource().getPlayerOrException(),
                                DoubleArgumentType.getDouble(context, "rads")) ? 1 : 0))));
    }

    private static int rank(ServerPlayer medic) {
        return NuclearAdaptations.rank(medic, Perk.MEDICINE);
    }

    private static boolean dose(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var id = NuclearProgress.itemId(stack);
        return id.equals(NuclearProgress.itemId("radaway")) || id.equals(NuclearProgress.itemId("radaway_slow"));
    }

    private static boolean loaded(ItemStack stack) {
        return dose(stack) && stack.hasTag() && stack.getTag().hasUUID(INJECTOR);
    }

    private static boolean space(ServerPlayer player, ItemStack stack) {
        return stack.getCount() == 1 || player.getInventory().getFreeSlot() >= 0;
    }

    static boolean load(ServerPlayer player, double threshold) {
        var stack = player.getMainHandItem();
        if (!player.isAlive() || player.isUsingItem() || player.containerMenu != player.inventoryMenu
                || !dose(stack) || rank(player) < 2 || !space(player, stack) || !(threshold > 0) || !Double.isFinite(threshold)) {
            player.displayClientMessage(Component.literal("Field Medic II: hold RadAway and leave a slot free."), true);
            return false;
        }
        var single = stack;
        if (stack.getCount() > 1) {
            int slot = player.getInventory().getFreeSlot();
            single = stack.split(1);
            player.getInventory().setItem(slot, single);
        }
        var data = single.getOrCreateTag();
        data.putUUID(INJECTOR, player.getUUID());
        data.putUUID(CARTRIDGE, UUID.randomUUID());
        data.putDouble(LIMIT, threshold);
        player.displayClientMessage(Component.literal("Injector loaded. One RadAway at " + threshold + " rad."), true);
        return true;
    }

    private static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % 10 != 0 || !player.isAlive() || player.isUsingItem()
                || player.containerMenu != player.inventoryMenu || !(PlayerRadiation.dose(player) > 0) || rank(player) < 2) return;
        for (ItemStack stack : player.getInventory().items) {
            if (loaded(stack) && player.getUUID().equals(stack.getTag().getUUID(INJECTOR))
                    && PlayerRadiation.dose(player) >= stack.getTag().getDouble(LIMIT)) {
                treat(player, stack);
                return;
            }
        }
    }

    private static ServerPlayer companion(ServerPlayer medic) {
        var eye = medic.getEyePosition();
        var end = medic.pick(5, 1, false).getLocation();
        var hit = ProjectileUtil.getEntityHitResult(medic, eye, end, medic.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                entity -> entity instanceof ServerPlayer patient && patient.isAlive() && GameplaySkillXp.eligible(patient), 25);
        return hit != null && hit.getEntity() instanceof ServerPlayer patient && medic.hasLineOfSight(patient) ? patient : null;
    }

    private static Offer offer(ServerPlayer medic) {
        if (!dose(medic.getMainHandItem()) || loaded(medic.getMainHandItem()) || medic.isUsingItem() || rank(medic) < 1) return null;
        var patient = companion(medic);
        if (patient == null || !NuclearAccess.allows(medic, Perk.MEDICINE, patient.blockPosition(), false)) return null;
        return new Offer("Offer 1 RadAway to " + patient.getScoreboardName(), true);
    }

    private static ServerPlayer pending(ServerPlayer patient) {
        var invite = OFFERS.get(patient);
        if (invite == null || !patient.getMainHandItem().isEmpty()) return null;
        var medic = invite.medic.get();
        if (medic == null || medic.isRemoved() || !medic.isAlive() || medic.isUsingItem() || patient.tickCount >= invite.expires
                || medic.level() != patient.level() || medic.distanceToSqr(patient) > 25 || !medic.hasLineOfSight(patient)
                || medic.getMainHandItem() != invite.dose || !dose(invite.dose) || loaded(invite.dose) || rank(medic) == 0
                || !NuclearAccess.allows(medic, Perk.MEDICINE, patient.blockPosition(), false)) return null;
        return medic;
    }

    static Offer post(ServerPlayer player, boolean apply) {
        var stack = player.getMainHandItem();
        boolean stocking = dose(stack) && !loaded(stack);
        if (!stocking && (!stack.isEmpty() || !(PlayerRadiation.dose(player) > 0))) return null;
        var pos = NuclearAccess.target(player);
        if (pos == null || !(player.level().getBlockEntity(pos) instanceof BarrelBlockEntity barrel)
                || !NuclearAccess.allows(player, Perk.MEDICINE, pos, false) || player.isUsingItem()) return null;
        var saved = barrel.saveWithoutMetadata();
        if (saved.contains("LootTable") || !LockCode.fromTag(saved).unlocksWith(stack)) return null;
        var data = barrel.getPersistentData();
        UUID owner = data.hasUUID(POST) ? data.getUUID(POST) : null;
        if (stocking) {
            if (rank(player) < 3 || owner != null && !owner.equals(player.getUUID())) return null;
            for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
                var supply = barrel.getItem(slot);
                if (!supply.isEmpty() && (!ItemStack.isSameItemSameTags(stack, supply) || supply.getCount() >= supply.getMaxStackSize())) continue;
                if (apply) {
                    if (supply.isEmpty()) barrel.setItem(slot, stack.split(1));
                    else {
                        stack.shrink(1);
                        supply.grow(1);
                    }
                    data.putUUID(POST, player.getUUID());
                    barrel.setChanged();
                }
                return new Offer("Stock treatment post: 1 RadAway", true);
            }
            return new Offer("Treatment post full", false);
        }
        if (owner == null) return null;
        var medic = player.server.getPlayerList().getPlayer(owner);
        if (medic == null || medic.level() != player.level() || !medic.isAlive() || rank(medic) < 3
                || !NuclearAccess.allows(medic, Perk.MEDICINE, pos, false)) return null;
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            var supply = barrel.getItem(slot);
            if (!dose(supply) || loaded(supply)) continue;
            if (apply && treat(player, supply)) barrel.setChanged();
            return new Offer("Take treatment: 1 RadAway from post", true);
        }
        return new Offer("Treatment post empty", false);
    }

    public static boolean assisted(ServerPlayer player) {
        return ASSISTED.contains(player.getUUID());
    }

    private static boolean treat(ServerPlayer patient, ItemStack medicine) {
        if (!GameplaySkillXp.eligible(patient) || !patient.isAlive() || patient.isUsingItem() || !dose(medicine)
                || !(PlayerRadiation.dose(patient) > 0) || !ASSISTED.add(patient.getUUID())) return false;
        try {
            int before = medicine.getCount();
            medicine.finishUsingItem(patient.level(), patient);
            boolean paid = medicine.getCount() == before - 1;
            patient.displayClientMessage(Component.literal(paid ? "RadAway treatment started." : "RadAway isn't ready yet."), true);
            return paid;
        } finally {
            ASSISTED.remove(patient.getUUID());
        }
    }
}
