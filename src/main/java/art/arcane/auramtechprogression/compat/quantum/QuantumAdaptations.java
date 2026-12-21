package art.arcane.auramtechprogression.compat.quantum;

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

public final class QuantumAdaptations {
    private static final Id SKILL = Id.parse(QuantumProgress.SKILL.toString());

    private QuantumAdaptations() {}

    public enum Perk {
        MINE("luminous_prospecting", "Blind Spot", "quantum_ore", "mine/luminous", "Mine Quantum Ore.",
                "Sneak-use with Observation Essence offhand. Scans do not collapse blocks.",
                "Sneak-use a compass on a block to preview up to 8 unobserved qBlocks within 6 blocks.",
                "Use paper on a qBlock to mark your angle. Repeat to remove it.",
                "Sneak-use an empty map on a block to trace a path to your marks. Watch their faces as you walk."),
        IMPRINT("imprint_recovery", "Schrödinger's Workshop", "observation_essence", "imprint", "Program a block.",
                "Sneak-use with Observation Essence offhand. Other observers keep their view.",
                "Use a book on a qBlock to read the programmed side you touched.",
                "Use a clock on a face you're watching to hold it for 10 seconds after you look away.",
                "Hold up to 16 faces. Sneak-use string on a block to release them together. The next observation can change them."),
        PAIR("resonant_pairing", "Twin Witness", "entanglement_essence", "pair", "Make an entangled pair.",
                "Sneak-use with Observation Essence offhand. Keep both ends loaded and within 32 blocks.",
                "Use a glass pane on a paired block to see which ends are watched.",
                "Use a bell there to ring once when both ends clear.",
                "Use a repeater to queue your viewing angle for the next clear moment. Wait up to a minute."),
        ICE("ice_salvage", "Cold Chain", "coolant_cell", "coolant/refill", "Refill a worn Coolant Cell.",
                "Sneak-use items on a paired Quantum Computer with Observation Essence offhand. Keep both stations loaded.",
                "Use Blue Ice to enable refills. Repeat to stop. Stay within 8 blocks. Each empty cell takes 1 Blue Ice from inventory.",
                "Use a gold nugget to save the last charge for an incoming load on an empty platform.",
                "Use a redstone torch to warn the far station and block a departure without coolant for the return."),
        COOLANT("cryogenic_recovery", "Freight Shadow", "quantum_computer", "swap/cargo", "Exchange actual cargo at paired stations.",
                "Sneak-use with Observation Essence offhand. Stay within eight blocks of your station.",
                "Use a chest to compare both cargo platforms.",
                "Use a tripwire hook to seal both loads. Changes stop your swap. Repeat to unseal.",
                "Use a hopper to request a return shipment once your platform is empty. Costs one charge. Wait up to a minute.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "quantum/" + path);
            this.name = name;
            this.item = Id.of("qcraft", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new QuantumPerk(perk));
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
        if (!pos.closerToCenterThan(player.position(), edit ? 32 : 72) || !QuantumControls.permitted(player, pos, edit)
                || rank(player, perk) < required) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id).map(power -> power.getActiveInteractLevel(ref, target) >= required
                && (!edit || power.getActiveBlockPlaceLevel(ref, target) >= required
                && power.getActiveBlockBreakLevel(ref, target) >= required)).orElse(false);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, QuantumProgress.qualifies(player, perk.proof));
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

    private static final class QuantumPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private QuantumPerk(Perk perk) {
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
