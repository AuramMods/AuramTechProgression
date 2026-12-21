package art.arcane.auramtechprogression.compat.pneumatics;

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
import art.arcane.auram.compat.adapt.LegacyUnlocks;
import art.arcane.auramprogression.visibility.VisibilityAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class PneumaticsAdaptations {
    static final Id SKILL = Id.parse(PneumaticsProgress.SKILL.toString());

    private PneumaticsAdaptations() {}

    public enum Perk {
        VENT("pump_technique", "Compressed Vent", "manual_compressor", "air/manual_cycle",
                CompressedVent.UNLOCK, "Fire an 8-block air jet to open a clear lane through smoke and blowing sand.", "", "", ""),
        UV("photolithography", "Pressure Print", "uv_light_box", "circuit/printed",
                "Expose a board you loaded into a UV Light Box.", "Light up leaks along a pressure line.",
                "Aim an exposed PCB at a tube and tap Adapt action. No cost or cooldown.",
                "Tap a Safety Valve to lay down the board. It vents pressure spikes for 60 seconds. Pick it up to stop.",
                "Lay two boards on connected valves. They vent the threatened branch early."),
        COUPLER("charge_coupler", "Buddy Hose", "charging_station", "air/charged_tool",
                "Load a tool into a Charging Station and let it take air.", "Feed up to 250 mL to your other tool or suit.",
                "Hold an air canister and tap Adapt action. No cooldown.",
                "Aim at your drone or a player holding a feather. Tap to clip or release. Feeds 250 mL each second within 8 blocks.",
                "Hold a redstone torch in your other hand and tap to set a reserve. Your clipped pilot gets air automatically when low."),
        DRILL("efficient_drill", "Air Chisel", "jackhammer", "tools/drilled",
                "Spend air to mine a block with a Jackhammer.", "Lift a solid block one space without breaking it.",
                "Aim the Jackhammer and tap Adapt action. Tap again to lower. Cost: 100 mL per lift. No cooldown.",
                "Hold a stick in your other hand and tap to slide it right for 50 mL.",
                "Aim at gravel to hold up to five falling blocks for 10 seconds. Cost: 100 mL per block."),
        BOOTS("boot_regulation", "Jet Turn", "pneumatic_boots", "armor/paid_lift",
                "Spend air to fly with a Jet Boots Upgrade.", "Brake and hover in midair.",
                "Hold Adapt action in flight. Cost: 100 mL per second. No cooldown.",
                "Hold a stick in your main hand to kick right or your other hand to kick left.",
                "Face downwind outdoors to ride a strong gust. Turn away to brake."),
        DRONE("propeller_trim", "Rescue Drone", "drone", "drone/export",
                "Deliver items to an inventory with your drone.", "Send your drone to drop an air canister at a GPS pin.",
                "Aim a GPS Tool at your drone. Hold a charged canister in your other hand and tap Adapt action. Range: 32 blocks. Drone: 40 mL/s plus flight, up to 20 seconds.",
                "A pilot at the pin can hold a feather to dock and refill their suit.",
                "Hold a lead instead of the canister to tow a falling pilot holding a feather to a nearby ledge.");

        final Id id;
        private final String name;
        private final Id item;
        final String proof;
        private final String description;
        final String unlock;
        final String controls;
        final String second;
        final String third;

        Perk(String path, String name, String item, String proof, String unlock, String description, String controls, String second, String third) {
            id = Id.of("auram", "pneumatics/" + path);
            this.name = name;
            this.item = Id.of("pneumaticcraft", item);
            this.proof = proof;
            this.description = description;
            this.unlock = unlock;
            this.controls = controls;
            this.second = second;
            this.third = third;
        }

        int rank(ServerPlayer player) {
            return available(player, this) ? VisibilityAccess.rank(player, SKILL, id) : 0;
        }

    }

    static void register(ContentRegistrar registrar) {
        var messages = MessageBundle.builder();
        for (Perk perk : Perk.values()) {
            String key = "adaptation." + perk.id.path().replace('/', '.');
            messages.message(key + ".name", perk.name);
            messages.message(key + ".description", perk.description);
            registrar.adaptation(SKILL, perk.id, () -> new PneumaticsPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, PneumaticsProgress.has(player, perk.proof));
    }

    public static final class Unlocks {
        @Handle
        public void onLearn(AdaptationLearnEvent event) {
            if (!SKILL.equals(event.skill())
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

    private static final class PneumaticsPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private PneumaticsPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            if (perk == Perk.VENT) {
                CompressedVent.stats(level, lines);
                return;
            }
            lines.addLore("Unlock: " + perk.unlock);
            lines.addLore("I: " + perk.description);
            lines.addLore(perk.controls);
            if (level >= 2) lines.addLore("II: " + perk.second);
            if (level >= 3) lines.addLore("III: " + perk.third);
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
