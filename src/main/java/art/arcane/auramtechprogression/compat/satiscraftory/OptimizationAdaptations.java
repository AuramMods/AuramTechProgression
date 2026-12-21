package art.arcane.auramtechprogression.compat.satiscraftory;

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

public final class OptimizationAdaptations {
    private static final Id SKILL = Id.parse(OptimizationProgress.SKILL.toString());

    private OptimizationAdaptations() {}

    public enum Perk {
        THERMAL("thermal_tuning", "Smoke Signals", "smelter", "machine/smelter", "Smelt an item in your Smelter.",
                "Your Smelter warns you automatically. Hold a redstone torch offhand for Adapt actions.",
                "A refused feed gives two puffs for a jam or a hiss for low power. Each Smelter waits 2s between alerts.",
                "Press Adapt with a compass at the Smelter to trace the blockage.",
                "Hold a Redstone Lamp and press Adapt at a placed Redstone Lamp. Stay within 32 blocks. Two flashes mean a jam, one long flash means low power."),
        EFFICIENT("efficient_assembly", "Line Change", "constructor", "machine/craft", "Finish a crafting job.",
                "Use Adapt at your crafter with a redstone torch offhand. Keep the line within 32 blocks.",
                "Use a book to record the recipes on a connected line of up to 24 devices.",
                "Use paper to drain old inputs into your inventory and apply the saved recipes.",
                "Sneak with paper to switch back after the selected machine produces that many items, rounded up to whole batches."),
        STAGING("production_staging", "Production Staging", "assembler", "machine/multistage", "Run an Assembler or Manufacturer.",
                "Use Adapt with a hopper and a redstone torch offhand at each machine to toggle staging.",
                "Reserve space for one complete batch and draw a complete set from the barrel above.",
                "Sneak with a sample output to queue the next recipe. Stock its parts in the barrel.",
                "Share barrels across your staged machines. The oldest ready order gets first pick."),
        SALVAGE("cargo_salvager", "Belt Rider", "conveyor_2", "belt/pickup", "Pick up moving cargo.",
                "Hold a redstone torch offhand. Aim at a belt and use Adapt with a feather.",
                "Ride beside the cargo. Sneak to step off.",
                "Look toward an outgoing belt at a splitter to steer.",
                "While riding, aim a lead at passing cargo and press Adapt to take a parcel into inventory. Repeat at another belt to send it."),
        RELEASE("quick_release", "Pit Stop", "conveyor_3", "belt/dismantle", "Dismantle a belt.",
                "Use Adapt with shears and a redstone torch offhand at the start of your belt.",
                "Lift a loaded span. Rebuild it normally and restore its cargo in order with the same gesture.",
                "Restore onto a different empty route of sufficient length. Connect its ends before restoring.",
                "While carrying a span, use a repeater on a parallel belt one block away for a one-minute bypass. Repeat to stop."),
        READOUT("routing_readout", "Traffic Control", "smart_splitter", "route/smart", "Route an item through your Smart Splitter.",
                "Use Adapt with a redstone torch offhand at your Smart Splitter.",
                "Use a compass to trace the queued item to the first blocked port.",
                "Use a lever to toggle your existing overflow route for one minute.",
                "Press Adapt with redstone dust on at least two output faces. Stack size sets each share for linked splitters for 1 minute. Clear with a lever.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "optimization/" + path);
            this.name = name;
            this.item = Id.of("satiscraftory", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new OptimizationPerk(perk));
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
        if (!pos.closerToCenterThan(player.position(), edit ? 32 : 72) || !FactoryFloor.permitted(player, pos, edit)
                || rank(player, perk) < required) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id).map(power -> power.getActiveInteractLevel(ref, target) >= required
                && (!edit || power.getActiveBlockPlaceLevel(ref, target) >= required
                && power.getActiveBlockBreakLevel(ref, target) >= required)).orElse(false);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, OptimizationProgress.has(player, perk.proof));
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

    private static final class OptimizationPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private OptimizationPerk(Perk perk) {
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
