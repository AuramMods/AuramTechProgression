package art.arcane.auramtechprogression.compat.nuclear;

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
import art.arcane.auram.compat.adapt.LegacyUnlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class NuclearAdaptations {
    private static final Id SKILL = Id.parse(NuclearProgress.SKILL.toString());

    private NuclearAdaptations() {}

    public enum Perk {
        BLUEPRINT("processor_calibration", "Reactor Blueprint", "solid_fission_controller", "assembly/blueprint",
                "Find missing reactor parts before you load fuel.", "Craft a fission controller."),
        FURNACE("sustained_heat", "Hot Brick", "nuclear_furnace", "shop/furnace",
                "Carry a Nuclear Furnace's remaining burn in a brick.", "Smelt in a Nuclear Furnace."),
        SURVEY("shield_fit", "Fallout Survey", "geiger_counter", "field/survey",
                "See harmful radiation on your map and minimap.", "Take a Geiger reading."),
        MEDICINE("field_medicine", "Field Medic", "radaway", "field/treat",
                "Offer RadAway to an exposed companion.", "Use RadAway to treat a dose."),
        SCRUBBER("filter_tuning", "Clean Room", "radiation_scrubber", "field/running",
                "See where fallout gets past a running Scrubber.", "Run a Radiation Scrubber with your own media."),
        LINE("wasteland_surefoot", "Survey Line", "minecraft:compass", "field/wasteland",
                "Follow a beacon home through fallout.", "Enter the Wasteland.");

        final Id id;
        private final String name;
        private final Id item;
        private final String proof;
        private final String description;
        private final String lore;

        Perk(String path, String name, String item, String proof, String description, String lore) {
            id = Id.of("auram", "nuclear/" + path);
            this.name = name;
            this.item = item.contains(":") ? Id.parse(item) : Id.of("nuclearcraft", item);
            this.proof = proof;
            this.description = description;
            this.lore = lore;
        }
    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new NuclearPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    public static int rank(Player actor, Perk perk) {
        if (!(actor instanceof ServerPlayer player) || !GameplaySkillXp.eligible(player) || !available(player, perk)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        return AdaptApi.content().adaptation(perk.id).map(adaptation -> {
            int active = adaptation.getActiveLevel(profile.player());
            active = Math.min(active, profile.skill(SKILL).adaptations().getOrDefault(perk.id, 0));
            return Math.max(0, Math.min(3, active));
        }).orElse(0);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, NuclearProgress.qualifies(player, perk.proof));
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
                    reference.handle().displayClientMessage(Component.literal(perk.lore), true);
                }
                return;
            }
        }
    }

    private static final class NuclearPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private NuclearPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            if (perk == Perk.BLUEPRINT) {
                lines.addLore("Unlock: " + perk.lore);
                lines.addLore("I: Aim a controller at the shell. Press Adapt action to mark missing parts. An empty hand works on a placed controller.");
                if (level >= 2) lines.addLore("II: Scan an assembled reactor to trace neutron paths and find cooling gaps. Hold a test fuel in your off hand to choose it.");
                if (level >= 3) lines.addLore("III: Scan a second layout with the same test fuel within 5 minutes to compare heat and cooling.");
                lines.addLore("No fuel spent. One scan per second.");
                return;
            }
            if (perk == Perk.FURNACE) {
                lines.addLore("Unlock: " + perk.lore);
                lines.addLore("I: Hold a brick. Press Adapt action at a burning Nuclear Furnace. Repeat at a cold one to return the heat.");
                if (level >= 2) lines.addLore("II: Hold the input in your off hand. Press Adapt action to smelt it. Each item costs 10 burn ticks.");
                if (level >= 3) lines.addLore("III: Empty your off hand. Crack the brick to thaw 8 blocks ahead and melt incoming snowballs for 10 seconds.");
                lines.addLore("Cracking costs the brick and its remaining heat. No cooldown.");
                return;
            }
            if (perk == Perk.MEDICINE) {
                lines.addLore("Unlock: " + perk.lore);
                lines.addLore("I: Aim RadAway at a friend. Press Adapt action. They accept with an empty hand.");
                if (level >= 2) lines.addLore("II: Hold RadAway and use /fieldmedic load <rads>. It fires once at that dose.");
                if (level >= 3) lines.addLore("III: Aim RadAway at a barrel. Press Adapt action to stock it. Travelers take treatment with an empty hand.");
                lines.addLore("One RadAway per treatment. Normal RadAway cooldown.");
                return;
            }
            if (perk == Perk.SURVEY) {
                lines.addLore("Unlock: " + perk.lore);
                lines.addLore("I: Click N on the map to show fallout. Gray crosses mean unknown.");
                if (level >= 2) lines.addLore("II: Follow drift arrows. Right-click N to mute approach clicks.");
                if (level >= 3) lines.addLore("III: Alt-click a destination to compare routes. Click it again to clear.");
                lines.addLore("No fuel or cooldown. Use a Geiger Counter for exact readings.");
                return;
            }
            lines.addLore("Unlock: " + perk.lore);
            if (perk == Perk.SCRUBBER) {
                lines.addLore("I: Aim an empty hand at a running Scrubber and press Adapt action. Blue marks its reach. Orange marks incoming fallout.");
                if (level >= 2) lines.addLore("II: Use a Geiger Counter to move cleaning one chunk upwind. Repeat to reset.");
                if (level >= 3) lines.addLore("III: Use redstone dust to link up to 8 Scrubbers. Two or more follow the wind. Repeat to unlink.");
                lines.addLore("Stay within 64 blocks. Normal media and FE costs. No cooldown.");
            } else {
                lines.addLore("I: Aim a compass at a redstone torch. Press Adapt action to mark home. Use the compass again to follow the signal.");
                if (level >= 2) lines.addLore("II: Mark up to 32 torches, starting at your portal. Follow them back in reverse order.");
                if (level >= 3) lines.addLore("III: Use a recovery compass to call teammates. Use /surveyline call <player> for one rescuer. Calls last 2 minutes. Wait 10 seconds between calls.");
                lines.addLore("Use /surveyline clear to start over. No charge.");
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
