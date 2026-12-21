package art.arcane.auramtechprogression.compat.draconicevolution;

import art.arcane.auram.compat.adapt.GameplaySkillXp;
import com.brandon3055.draconicevolution.api.capability.DECapabilities;
import com.brandon3055.draconicevolution.blocks.tileentity.TileFusionCraftingCore;
import com.brandon3055.draconicevolution.items.equipment.ModularBow;
import com.brandon3055.draconicevolution.items.tools.DislocatorAdvanced;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Map;
import java.util.WeakHashMap;

import static art.arcane.auramtechprogression.compat.draconicevolution.DraconicAdaptations.*;

public final class DraconicField {
    private static final Map<ServerPlayer, DraconicField> fields = new WeakHashMap<>();
    private final FusionMemory fusion = new FusionMemory();
    private final DragonsEye arrows = new DragonsEye();
    private final Lifeline beam = new Lifeline();
    private Rift rift;
    private int impact;
    private BlockPos dome;
    private int shots;
    private long until;

    private static DraconicField field(ServerPlayer player) {
        return fields.computeIfAbsent(player, unused -> new DraconicField());
    }

    public static void linked(ServerPlayer player, ItemStack tool) {
        if (benefit(player, Perk.LINK) > 0) field(player).beam.link(player, tool);
    }

    public static void blocked(ServerPlayer player, double damage) {
        if (damage <= 0 || benefit(player, Perk.SHIELD) == 0) return;
        int points = (int) Math.min(40, Math.ceil(damage));
        field(player).impact = points;
        tell(player, "Stored " + points + " impact. Spend it for " + (points * 1000) + " OP.");
    }

    public static void shot(ServerPlayer player, AbstractArrow arrow) {
        if (!player.isShiftKeyDown() || arrow.getOwner() != player) return;
        ItemStack off = player.getOffhandItem();
        if (off.is(Items.REDSTONE) && benefit(player, Perk.SHIELD) >= 2 && access(player, Perk.SHIELD, player.blockPosition())) {
            int damage = field(player).spend(player);
            if (damage > 0) arrow.setBaseDamage(arrow.getBaseDamage() + damage / Math.max(1, arrow.getDeltaMovement().length()));
        }
        boolean line = off.is(Items.TRIPWIRE_HOOK);
        if ((line || off.is(Items.STRING)) && benefit(player, Perk.BOW) >= (line ? 3 : 1)
                && access(player, Perk.BOW, player.blockPosition())) field(player).arrows.hang(player, arrow, line);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mark(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isShiftKeyDown()
                && player.getMainHandItem().getItem() instanceof ModularBow && event.getTarget() instanceof Monster monster
                && player.canReach(monster, 0) && player.hasLineOfSight(monster) && benefit(player, Perk.BOW) >= 2
                && access(player, Perk.BOW, monster.blockPosition()) && fields.containsKey(player)
                && field(player).arrows.mark(player, monster)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tap(LeftClickBlock event) {
        if (event.getUseBlock() == Event.Result.DENY || event.getUseItem() == Event.Result.DENY
                || event.getAction() != LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isSecondaryUseActive() || !player.canReach(event.getPos(), 0)
                || !player.level().hasChunkAt(event.getPos()) || !GameplaySkillXp.eligible(player)) return;
        BlockPos pos = event.getPos();
        ItemStack tool = player.getMainHandItem();
        DraconicField state = fields.get(player);
        String message;
        if ((tool.is(Items.PAPER) || tool.is(Items.STICK) || tool.is(Items.CLOCK) || tool.is(Items.HOPPER) || tool.is(Items.TORCH))
                && player.level().getBlockEntity(pos) instanceof TileFusionCraftingCore core) {
            int rank = benefit(player, Perk.FUSION);
            if (rank == 0 || !access(player, Perk.FUSION, pos)) return;
            message = field(player).fusion.use(player, core, rank);
        } else if (tool.is(Items.ENDER_PEARL)) {
            for (var owner : player.serverLevel().players()) {
                DraconicField other = fields.get(owner);
                if (owner == player || other == null || other.rift == null || !other.rift.held
                        || !other.rift.valid(owner) || !other.rift.near(player) || !other.rift.returned) continue;
                event.setCanceled(true);
                if (other.rift.travel(player)) other.rift = null;
                return;
            }
            return;
        } else if (state == null) return;
        else if (state.rift != null && tool.getItem() instanceof DislocatorAdvanced dislocator
                && state.rift.valid(player) && state.rift.near(player) && !state.rift.returned) {
            message = state.useRift(player, tool, dislocator);
        } else if (state.impact > 0 && (tool.is(Items.REDSTONE) || tool.is(Items.REDSTONE_BLOCK))
                && benefit(player, Perk.SHIELD) >= (tool.is(Items.REDSTONE_BLOCK) ? 3 : 1) && access(player, Perk.SHIELD, pos)) {
            message = state.release(player, pos, tool.is(Items.REDSTONE_BLOCK));
        } else if (state.beam.activeTool(player) && benefit(player, Perk.LINK) > 0 && access(player, Perk.LINK, pos)) {
            message = state.beam.use(player, pos, event.getFace());
            if (message == null) return;
        } else return;
        event.setCanceled(true);
        tell(player, message);
    }

    private int spend(ServerPlayer player) {
        int cost = impact * 1000;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            var storage = player.getItemBySlot(slot).getCapability(DECapabilities.OP_STORAGE).resolve().orElse(null);
            if (storage == null || storage.getOPStored() < cost || cost <= 0) continue;
            long paid = storage.modifyEnergyStored(-cost);
            if (paid != cost) {
                storage.modifyEnergyStored(paid);
                continue;
            }
            int amount = impact;
            impact = 0;
            return amount;
        }
        tell(player, cost == 0 ? "Block a hit first." : "Need " + cost + " OP in one piece of gear.");
        return 0;
    }

    private String release(ServerPlayer player, BlockPos center, boolean plant) {
        int amount = spend(player);
        if (amount == 0) return "Check your stored OP.";
        if (plant) {
            dome = center.above();
            shots = amount;
            until = player.level().getGameTime() + 200;
            return "Dome ready for " + amount + " shots.";
        }
        for (Monster target : player.level().getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(6))) {
            if (player.distanceToSqr(target) <= 36 && player.hasLineOfSight(target) && access(player, Perk.SHIELD, target.blockPosition())) {
                target.hurt(player.damageSources().playerAttack(player), amount);
                target.knockback(1.5, player.getX() - target.getX(), player.getZ() - target.getZ());
            }
        }
        player.serverLevel().sendParticles(ParticleTypes.SONIC_BOOM, player.getX(), player.getEyeY(), player.getZ(), 16, 2, 1, 2, 0);
        return "Released " + amount + " impact.";
    }

    private boolean protecting(ServerPlayer owner) {
        return shots > 0 && owner.level().getGameTime() < until && benefit(owner, Perk.SHIELD) == 3
                && access(owner, Perk.SHIELD, dome);
    }

    private boolean intercept(ServerPlayer owner, Projectile projectile, Vec3 point) {
        if (!projectile.isAlive() || shots <= 0 || point.distanceToSqr(Vec3.atCenterOf(dome)) > 36
                || !(projectile.getOwner() instanceof Monster) || !access(owner, Perk.SHIELD, BlockPos.containing(point))) return false;
        shots--;
        projectile.discard();
        owner.serverLevel().sendParticles(ParticleTypes.FLASH, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void impact(ProjectileImpactEvent event) {
        if (!(event.getProjectile().getOwner() instanceof Monster) || event.getProjectile().level().isClientSide) return;
        for (var owner : event.getProjectile().level().players()) {
            DraconicField state = fields.get(owner);
            if (state != null && owner instanceof ServerPlayer player && state.protecting(player)
                    && state.intercept(player, event.getProjectile(), event.getRayTraceResult().getLocation())) {
                event.setCanceled(true);
                return;
            }
        }
    }

    public static void blink(ServerPlayer player, Vec3 origin) {
        if (benefit(player, Perk.PEARL) == 0 || !access(player, Perk.PEARL, BlockPos.containing(origin))
                || !access(player, Perk.PEARL, player.blockPosition())) return;
        field(player).rift = new Rift(origin, player.position(), player.level().getGameTime() + 100, false, false);
        tell(player, "Tap with the Dislocator to return within five seconds.");
    }

    private record Rift(Vec3 origin, Vec3 arrival, long end, boolean held, boolean returned) {
        boolean near(ServerPlayer player) {
            return player.position().distanceToSqr(arrival) <= 16;
        }

        boolean valid(ServerPlayer player) {
            return end > player.level().getGameTime() && benefit(player, Perk.PEARL) >= (held ? 3 : 1)
                    && access(player, Perk.PEARL, BlockPos.containing(origin)) && access(player, Perk.PEARL, BlockPos.containing(arrival));
        }

        boolean travel(ServerPlayer actor) {
            var target = actor.getBoundingBox().move(origin.subtract(actor.position()));
            if (actor.isPassenger() || actor.isSleeping() || !access(actor, Perk.PEARL, actor.blockPosition())
                    || !access(actor, Perk.PEARL, BlockPos.containing(origin)) || !actor.level().hasChunksAt(BlockPos.containing(target.minX, target.minY, target.minZ),
                    BlockPos.containing(target.maxX, target.maxY, target.maxZ)) || !actor.level().noCollision(actor, target)
                    || actor.level().containsAnyLiquid(target)) {
                tell(actor, "The way back is blocked.");
                return false;
            }
            actor.connection.teleport(origin.x, origin.y, origin.z, actor.getYRot(), actor.getXRot());
            actor.fallDistance = 0;
            return true;
        }
    }

    private String useRift(ServerPlayer player, ItemStack tool, DislocatorAdvanced dislocator) {
        int rank = benefit(player, Perk.PEARL);
        if (player.getOffhandItem().is(Items.HOPPER) && rank >= 2) {
            for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, AABB.ofSize(rift.origin, 5, 5, 5))) {
                if (!access(player, Perk.PEARL, item.blockPosition()) || item.hasPickUpDelay()) continue;
                int count = item.getItem().getCount();
                item.playerTouch(player);
                if (item.isRemoved() || item.getItem().getCount() < count) return "Fetched an item.";
            }
            return "Nothing you can pick up there.";
        }
        if (player.getOffhandItem().is(Items.ENDER_PEARL) && rank == 3 && !rift.held) {
            if (dislocator.getFuel(tool) < 1) return "Load another pearl first.";
            dislocator.setFuel(tool, dislocator.getFuel(tool) - 1);
            rift = new Rift(rift.origin, rift.arrival, player.level().getGameTime() + 300, true, false);
            return "Return now. A companion can follow by tapping here with a pearl.";
        }
        if (!rift.travel(player)) return "Cannot return here.";
        rift = rift.held ? new Rift(rift.origin, rift.arrival, rift.end, true, true) : null;
        return "Returned.";
    }

    static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        DraconicField state = fields.get(player);
        if (state == null) return;
        state.fusion.tick(player);
        state.beam.tick(player);
        state.arrows.tick(player);
        if (state.impact > 0 && benefit(player, Perk.SHIELD) == 0) state.impact = 0;
        if (state.rift != null && !state.rift.valid(player)) state.rift = null;
        if (!state.protecting(player)) state.shots = 0;
        else {
            Vec3 center = Vec3.atCenterOf(state.dome);
            for (Projectile projectile : player.level().getEntitiesOfClass(Projectile.class, new AABB(state.dome).inflate(6))) {
                state.intercept(player, projectile, projectile.position());
            }
            double angle = player.tickCount * .4;
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, center.x + 6 * Math.cos(angle), center.y,
                    center.z + 6 * Math.sin(angle), 2, .1, .1, .1, 0);
        }
    }

    private static void clear(ServerPlayer player) {
        DraconicField state = fields.remove(player);
        if (state != null) state.fusion.cancel();
    }

    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }

    @SubscribeEvent public static void travel(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
}
