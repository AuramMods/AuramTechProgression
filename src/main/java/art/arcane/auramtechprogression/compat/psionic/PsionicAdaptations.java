package art.arcane.auramtechprogression.compat.psionic;

import art.arcane.adapt.api.AdaptApi;
import art.arcane.adapt.api.addon.ContentRegistrar;
import art.arcane.adapt.api.asset.Icon;
import art.arcane.adapt.api.content.AdaptationConfig;
import art.arcane.adapt.api.content.SimpleAdaptation;
import art.arcane.adapt.api.content.StatLines;
import art.arcane.adapt.api.event.AdaptationLearnEvent;
import art.arcane.adapt.api.text.MessageBundle;
import art.arcane.adapt.mod.platform.entity.ModPlayerRef;
import art.arcane.adapt.platform.event.Handle;
import art.arcane.adapt.platform.value.Id;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import vazkii.psi.api.PsiAPI;
import vazkii.psi.api.cad.ICAD;
import vazkii.psi.api.cad.RegenPsiEvent;
import vazkii.psi.api.internal.IPlayerData;
import vazkii.psi.api.spell.PreSpellCastEvent;
import vazkii.psi.common.item.armor.ItemPsimetalArmor;

public final class PsionicAdaptations {
    private static final ThreadLocal<ToolRepair> ACTIVE_REPAIR = new ThreadLocal<>();
    private static final Id SKILL = Id.parse(PsionicProgress.SKILL.toString());

    private PsionicAdaptations() {}

    public enum Perk {
        FOCUS("efficient_focus", "Efficient Focus", "cad_assembly_iron", "cast/manual",
                "Execute a paid spell directly from a held CAD with a Basic Spell Bullet.", "%d%% less Psi for ordinary personal CAD casting", 10, 20, 30),
        RESERVE("reserve_tuning", "Reserve Tuning", "cad_battery_basic", "cad/reserve_used",
                "Assemble a CAD with a battery and draw on its reserve during a paid cast.", "+%d regen points while your CAD battery is charging", 3, 6, 9),
        CONSTRUCT("lingering_constructs", "Lingering Constructs", "programmer", "construct/timed",
                "Place a temporary native conjured block or light.", "%d%% longer temporary constructs, up to 10 additional seconds", 50, 100, 150),
        REPAIR("psimetal_tempering", "Psimetal Tempering", "psimetal_pickaxe", "cast/tool",
                "Execute a spell triggered by a native Psimetal tool.", "%d Psi per point of stowed Psimetal tool repair", 135, 120, 105),
        SENSOR("sensor_capacitor", "Sensor Capacitor", "exosuit_sensor_trigger", "cast/sensor",
                "Execute a spell through a real native Exosuit trigger.", "%d%% less remaining Psi after the sensor's normal reserve credit", 16, 28, 40),
        LOOP("loop_stabilizer", "Loop Stabilizer", "spell_bullet_loop", "cast/loop_ended",
                "Resolve multiple Loopcast pulses and end the loop normally.", "%d%% less Psi per Loopcast pulse after the first two", 10, 20, 30);

        private final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;
        private final int[] benefits;

        Perk(String path, String name, String item, String proof, String description, String lore, int... benefits) {
            id = Id.of("auram", "psionic/" + path);
            this.name = name;
            this.item = Id.of("psi", item);
            this.proof = proof;
            this.description = description;
            this.lore = lore;
            this.benefits = benefits;
        }

        private int atRank(int rank) {
            return rank <= 0 ? 0 : benefits[Math.min(rank, benefits.length) - 1];
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new PsionicPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    public static int benefit(Player actor, Perk perk) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player) || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> perk.atRank(adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return PsionicProgress.has(player, perk.proof)
                && (perk != Perk.RESERVE || PsionicProgress.has(player, "cad/battery"));
    }

    static void cast(PreSpellCastEvent event) {
        var context = event.getContext();
        if (context == null || event.getCost() <= 0) return;
        if (context.tool.getItem() instanceof ItemPsimetalArmor) {
            event.setCost(discount(event.getPlayer(), event.getPlayerData(), event.getCad(), event.getCost(), Perk.SENSOR));
        } else if (context.tool.isEmpty() && context.castFrom != null
                && PsionicProgress.itemId("spell_bullet").equals(PsionicProgress.itemId(event.getBullet()))) {
            event.setCost(discount(event.getPlayer(), event.getPlayerData(), event.getCad(), event.getCost(), Perk.FOCUS));
        }
    }

    static void regen(RegenPsiEvent event) {
        if (!event.wasOverflowed() && event.getRegenCooldown() == 0 && event.getCadRegen() > 0
                && event.getCadPsi() < event.getCadPsiCapacity()) {
            int bonus = benefit(event.getPlayer(), Perk.RESERVE);
            if (bonus > 0) event.addRegen(bonus);
        }
    }

    public static int loopCost(Player actor, IPlayerData data, int completedPulses, int cost) {
        if (completedPulses < 2) return cost;
        return discount(actor, data, PsiAPI.getPlayerCAD(actor), cost, Perk.LOOP);
    }

    private static int discount(Player player, IPlayerData data, ItemStack stack, int cost, Perk perk) {
        if (cost <= 0 || data.isOverflowed() || !(stack.getItem() instanceof ICAD cad)) return cost;
        int stored = cad.getStoredPsi(stack);
        if (stored < 0 || (long) data.getAvailablePsi() + stored < cost) return cost;
        int percent = benefit(player, perk);
        return cost - (int) ((long) cost * percent / 100);
    }

    public static void repair(Player owner, Runnable operation) {
        int cost = benefit(owner, Perk.REPAIR);
        if (cost == 0) {
            operation.run();
            return;
        }
        var previous = ACTIVE_REPAIR.get();
        ACTIVE_REPAIR.set(new ToolRepair(owner, cost));
        try {
            operation.run();
        } finally {
            if (previous == null) ACTIVE_REPAIR.remove();
            else ACTIVE_REPAIR.set(previous);
        }
    }

    public static int repairCost(Player actor, int cost) {
        var repair = ACTIVE_REPAIR.get();
        return repair != null && repair.owner == actor && cost == 150 ? repair.cost : cost;
    }

    private record ToolRepair(Player owner, int cost) {}

    public static int constructLifetime(Player actor, int original) {
        int bonus = benefit(actor, Perk.CONSTRUCT);
        if (original <= 0 || bonus == 0) return original;
        return (int) Math.min(Integer.MAX_VALUE, original + Math.min(200L, (long) original * bonus / 100));
    }

    public static final class Unlocks {
        @Handle
        public void onLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill()) || event.forced()
                    || !(event.player() instanceof ModPlayerRef reference)) return;
            for (Perk perk : Perk.values()) {
                if (!perk.id.equals(event.adaptation())) continue;
                if (!available(reference.handle(), perk)) {
                    event.setCancelled(true);
                    reference.handle().displayClientMessage(Component.literal(perk.description), true);
                }
                return;
            }
        }
    }

    private static final class PsionicPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private PsionicPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.lore.formatted(perk.atRank(Math.max(1, level))));
        }
    }

    public static final class RankedConfig extends AdaptationConfig {
        public RankedConfig() {
            initialCost = 1;
            baseCost = 2;
            maxLevel = 3;
        }
    }
}
