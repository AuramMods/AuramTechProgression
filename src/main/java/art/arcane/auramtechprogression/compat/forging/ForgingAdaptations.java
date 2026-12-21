package art.arcane.auramtechprogression.compat.forging;

import art.arcane.auramtechprogression.compat.field.FieldActions;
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

public final class ForgingAdaptations {
    private static final Id SKILL = Id.parse(ForgingProgress.SKILL.toString());

    private ForgingAdaptations() {}

    public enum Perk {
        CADENCE("hammer_cadence", "Cut to Shape", "pick_head_cast", "field/harvest", "Mine with a suitable Tinker tool.",
                "Preview a cut with Adapt. Press again within five seconds to mine it for normal wear.",
                "Hold stone stairs offhand to cut steps.",
                "Hold a stone slab for an arch or a stone button for a round shaft.",
                "Sneak + Adapt with a stick offhand to trace up to 16 blocks. Stand at another wall and use Adapt to rotate and repeat the cut."),
        TEMPER("heat_treat", "Molten Edge", "hepatizon_ingot", "cast/metal_part", "Collect a metal part from a casting table.",
                "Adapt at a tank with a Tinker tool. Pay 90 mB of molten metal.",
                "Smelt drops from the next 16 blocks you mine.",
                "Sneak + Adapt when dipping for 16 armor charges instead. Each melee hit on a monster targets one damageable armor piece.",
                "Sneak + Adapt with blaze powder offhand to spend the coat on a hot wall for one second per charge."),
        PATCH("field_patch", "Spare Head", "repair_kit", "work/repair", "Repair a Tinker tool.",
                "Use Adapt with a tool in hand. Swaps do not repair wear.",
                "Hold a matching replacement head offhand. Fit it and take the old part back.",
                "Sneak to keep the old head on the tool. Adapt with an empty offhand to flip heads.",
                "With a complete set of parts in your hotbar and paper offhand, replace the whole set."),
        DRAW("true_draw", "Bowyer's Knot", "bow_limb_cast", "field/bow", "Hit a monster with a Tinker bow or crossbow.",
                "Press Adapt with a Tinker bow or crossbow. Fire within 20 seconds. The shot costs one string even if you miss.",
                "Hit a wall within 16 blocks to stretch a 30-second tripwire from where you fired.",
                "Arm a second arrow to span two walls up to 16 blocks apart.",
                "Sneak + Adapt with the bow to snap the line and fling trapped monsters."),
        PLATE("plate_temper", "Breakaway Plate", "chestplate_plating_cast", "gear/made_plate", "Make a piece of Plate armor.",
                "Wear Plate armor and hold an iron nugget. Spend 8 durability per release or throw.",
                "Press Adapt to escape a grab, cobweb or powder snow.",
                "Aim at a monster backed by a wall to pin it for five seconds.",
                "Press again to recall the plate and knock down monsters along the way."),
        TREAD("slime_tread", "Slime Sling", "sky_slime_ball", "travel/landing", "Land a fall in Traveler's Boots or Slime Boots.",
                "Wear the boots. Use Adapt in the air to aim your next bounce for 2 durability.",
                "Look sideways to launch in that direction on landing.",
                "Face an adjacent solid wall in midair and press Adapt to kick off. Horizontal speed: 0.8 to 2.5 blocks per tick. Wait 8 ticks between kicks.",
                "Sneak + Adapt in the air to launch nearby monsters on landing instead.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "forging/" + path);
            this.name = name;
            this.item = Id.of("tconstruct", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new ForgingPerk(perk));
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
        if (!pos.closerToCenterThan(player.position(), edit ? 32 : 72) || !FieldActions.permitted(player, pos, edit)
                || rank(player, perk) < required) return false;
        var ref = AuramAdapt.profile(player).player();
        var target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(perk.id).map(power -> power.getActiveInteractLevel(ref, target) >= required
                && (!edit || power.getActiveBlockPlaceLevel(ref, target) >= required
                && power.getActiveBlockBreakLevel(ref, target) >= required)).orElse(false);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, ForgingProgress.has(player, perk.proof));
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

    private static final class ForgingPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private ForgingPerk(Perk perk) {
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
