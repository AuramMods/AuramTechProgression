package art.arcane.auramtechprogression.compat.projecte;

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
import art.arcane.adapt.platform.value.Loc;
import art.arcane.auram.compat.adapt.AuramAdapt;
import art.arcane.auram.compat.adapt.AuramSkills;
import art.arcane.auram.compat.adapt.GameplaySkillXp;
import art.arcane.auram.compat.adapt.LegacyUnlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;

public final class EquivalenceAdaptations {
    private static final Id SKILL = Id.parse(EquivalenceProgress.SKILL.toString());

    private EquivalenceAdaptations() {}

    public enum Perk {
        LEDGER("ledger_scholar", "Matter Bond", "transmutation_table", "exchange/burn", "Burn an item for EMC.",
                "Reserve EMC for blast repairs. Keep a Philosopher's Stone offhand. Confirm each quote in air within 30s. Sneak-use in air to refund.",
                "Sneak-use paper on a learned block. Use it in air to reserve the price.",
                "Sneak-use a book on opposite wall corners within 30s to cover up to 128 blocks.",
                "Sneak-use an empty map on opposite room corners within 30s. Use in air to confirm, then again to rebuild within 32 blocks."),
        DIVINING("deep_divining", "Diviner's Cut", "divining_rod_3", "survey/scan", "Scan with a Divining Rod.",
                "Find the richest seam in a sweep and trade it for a building block.",
                "Scan normally for a free bearing to the richest deposit.",
                "Scan from another position within 30s to pinpoint the same deposit.",
                "Sneak-use the rod on ore with a learned block offhand. Each of up to 16 trades uses a suitable pick once and settles the EMC difference."),
        KLEIN("klein_calibration", "Star Wallet", "klein_star_ein", "relay/charge_klein", "Charge a Klein Star in your Relay.",
                "Sealing lists your sample and learned hotbar items. Sneak-use the Klein Star with an empty offhand to recover unused EMC.",
                "Sneak-use the star with a learned stack offhand to seal its price as your limit. Use the star to buy one offhand item.",
                "Sneak-use on a crouching friend holding paper. Keep the star. Only they can spend. They use paper in air with a listed item offhand. Both must know it.",
                "Share the remaining budget equally among up to 4 friends."),
        HEAT("refined_heat", "Heat Sink", "dm_furnace", "furnace/smelt", "Smelt in your Matter Furnace.",
                "Move waste heat from a Collector or Condenser into your Matter Furnace.",
                "Sneak-use a blaze rod on a hot machine beside your furnace. Each burn tick costs 100 heat.",
                "Hold a Thermal Fluid Reservoir offhand to store up to 1,600 ticks. Repeat at the furnace to unload.",
                "Hold a redstone torch offhand to toggle automatic drain and cutoff when all adjacent furnaces fill. Stay within 32 blocks."),
        STEP("stepped_condensation", "Matter Palette", "condenser_mk1", "condenser/output", "Condense an item in your Condenser.",
                "Build with actual Condenser output within 32 blocks.",
                "Sneak-use the matching learned block on your Condenser with a brush offhand. Place to refill from output.",
                "Bind more blocks. Use the brush in air to draw the next available block.",
                "Sneak-use the brush on a wall with a bound block offhand to swap up to 16 blocks and reclaim the originals."),
        REPAIR("careful_repair", "Last Thread", "repair_talisman", "repair/action", "Mend your gear with a Repair Talisman.",
                "Catch a failing tool without speeding up repairs.",
                "Carry a Repair Talisman and leave a slot free to put away your main tool at its last point of durability.",
                "Carry a matching spare to draw it while your tool mends.",
                "When the spare wears out, draw the fully repaired original first.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "equivalence/" + path);
            this.name = name;
            this.item = Id.of(EquivalenceProgress.MOD, item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.ranks = ranks;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new EquivalencePerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    static int rank(ServerPlayer player, Perk perk) {
        if (!GameplaySkillXp.eligible(player) || !player.isAlive() || !player.mayBuild() || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        int learned = profile.skill(SKILL).adaptations().getOrDefault(perk.id, 0);
        return AdaptApi.content().adaptation(perk.id)
                .map(adaptation -> Math.min(Math.min(3, learned), adaptation.getActiveLevel(profile.player()))).orElse(0);
    }

    static boolean permits(ServerPlayer player, Perk perk, int required, BlockPos pos, boolean edit) {
        if (!pos.closerToCenterThan(player.position(), edit ? 32 : 72) || !Alchemy.permitted(player, pos, edit)
                || rank(player, perk) < required) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id).map(power -> power.getActiveInteractLevel(ref, target) >= required
                && (!edit || power.getActiveBlockPlaceLevel(ref, target) >= required
                && power.getActiveBlockBreakLevel(ref, target) >= required)).orElse(false);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, EquivalenceProgress.has(player, perk.proof));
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
                    reference.handle().displayClientMessage(Component.literal(perk.unlock), true);
                }
                return;
            }
        }
    }

    private static final class EquivalencePerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private EquivalencePerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.unlock);
            for (int index = 0; index < Math.max(1, Math.min(3, level)); index++) {
                lines.addLore("I".repeat(index + 1) + ": " + perk.ranks[index]);
            }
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
