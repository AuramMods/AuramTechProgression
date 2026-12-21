package art.arcane.auramtechprogression.compat.thermal;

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
import net.minecraftforge.fml.ModList;
import art.arcane.auramtechprogression.compat.field.FieldActions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;

public final class ThermodynamicsAdaptations {
    private static final Id SKILL = Id.parse(ThermodynamicsProgress.SKILL.toString());

    private ThermodynamicsAdaptations() {}

    public enum Perk {
        PROCESS("calibrated_process", "Cold Snap", "machine_chiller", "batch/machine_chiller", "Finish a batch in your Blast Chiller.",
                "Freeze running water with a paid batch.",
                "Hold exactly one snowball. Press Adapt at your chiller after a batch, then at a leak to freeze it for 20 seconds.",
                "Sneak + Adapt at a waterfall for up to eight ice steps.",
                "Adapt at your ice to shatter it and sweep monsters downstream."),
        HEAT("heat_recovery", "Heat Exchange", "dynamo_stirling", "generation/any", "Generate power in your Dynamo.",
                "Carry up to 1,600 burn ticks in a Fluid Reservoir.",
                "With the reservoir offhand, Adapt at the Dynamo to bank exhaust. Hold food and sneak + Adapt to cook one for its smelting time.",
                "Adapt at a Blaze Burner under a boiler tank to fuel it for 100 ticks.",
                "Adapt at a stopped loaded cart on rails. Spend all stored heat, at least 20 ticks, to launch it uphill."),
        DRIVE("lean_drive", "Flux Arc", "flux_drill", "tool/mined", "Mine with a charged Fluxbore or Fluxsaw.",
                "Discharge 200 RF from your tool per arc.",
                "Adapt at ore to light its exposed faces for 20 seconds.",
                "Aim at an armored monster to shock it and up to three armored neighbors.",
                "Aim at an empty machine to draw up to 2,000 FE from an adjacent battery."),
        WATER("water_steward", "Rain Rail", "watering_can", "water/crops", "Water a Thermal crop with a Watering Can.",
                "Stay within 32 blocks of the Fluid Tank Minecart. Send it past the marked rail to water up to 8 crops for 100 mB each.",
                "Press Adapt with a Watering Can at the parked cart. Face along the row and repeat at farmland near a rail (4 across, 2 up or down).",
                "Mark up to four strips, each with its own nearest rail stop.",
                "Skip fully wet soil. Below 800 mB, the cart returns on straight, level track to refill from a tank beside its starting rail."),
        PUMP("pump_tuning", "Reversible Flow", "servo_attachment", "fluid/any", "Move fluid through a Servo on your Fluiduct.",
                "Control a loaded Fluiduct with a Crescent Hammer.",
                "Press Adapt at your Servo face to return up to a bucket from a machine to its supply. This pauses the Servo for 1 minute. Repeat to resume early.",
                "Adapt at a drum to mark it. Sneak + Adapt at the Servo to flush up to eight buckets there.",
                "Mark another tank with sneak + Adapt. Flush again to draw a bucket of the second fluid into an empty line."),
        AIR("submerged_reserve", "Air Line", "underwater_minecart", "cart/air", "Take a breath in a submerged Underwater Minecart.",
                "Keep a lead in hand and stay within 16 blocks.",
                "Adapt with a lead at a parked dive cart to breathe from its air supply. Press again to disconnect.",
                "Sneak + Adapt to reel yourself back along a clear path.",
                "Let a second diver opt in with a lead. Reel both back together.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        private final String unlock;
        private final String[] ranks;

        Perk(String path, String name, String item, String proof, String unlock, String description, String... ranks) {
            id = Id.of("auram", "thermodynamics/" + path);
            this.name = name;
            this.item = Id.of("thermal", item);
            this.proof = proof;
            this.description = description;
            this.unlock = "Unlock: " + unlock;
            this.ranks = ranks;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String module = switch (perk) {
                case HEAT, PROCESS -> "thermal_expansion";
                case DRIVE -> "thermal_innovation";
                case WATER -> "thermal_cultivation";
                case PUMP -> "thermal_dynamics";
                case AIR -> "thermal_locomotion";
            };
            if (!ModList.get().isLoaded(module)) continue;
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new ThermodynamicsPerk(perk));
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
        return LegacyUnlocks.eligible(player, perk.id, ThermodynamicsProgress.has(player, perk.proof));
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

    private static final class ThermodynamicsPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private ThermodynamicsPerk(Perk perk) {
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
