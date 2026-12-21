package art.arcane.auramtechprogression.compat.create.progression;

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
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class CreationistAdaptations {
    private static final Id SKILL = Id.parse(CreationistProgress.SKILL.toString());

    private CreationistAdaptations() {}

    enum Perk {
        MILL("millstone_clock", "Kickstart", "millstone", "work/mill",
                "Bank hand-cranked turns. Spend them to restart a shaft or hand rotation to a second line.",
                "Run your Millstone until it produces an item.",
                "Sneak-use a clock on an idle Hand Crank 4 times, 0.5s apart. Each turn adds 1 exhaustion.\nSneak-use the clock on a stopped shaft with a crank attached to turn it for 2s.",
                "Sneak-use a lever on the shaft instead to run it backward.",
                "Sneak-use a compass on a running shaft, then on a shaft with a crank within 16 blocks and 30s.\nOne charge drives the second shaft for up to 5s while the first runs."),
        MIX("mixer_dwell", "Test Kitchen", "mechanical_mixer", "work/mix",
                "Preview a Mixer's next batch, lock its recipe, or run several Basins in order.",
                "Finish a Basin recipe with your Mixer.",
                "Sneak-use a book on a Basin under a Mixer to preview the next recipe. No cost or cooldown.",
                "Sneak-use paper on your Basin to lock the recipe and reject wrong inputs. Repeat to unlock.",
                "Sneak-use a redstone torch on 2 to 8 locked Basins within 16 blocks of the first. Mark each within 30s.\nRepeat on the first to finish. Supply each for one batch per round in marked order."),
        SPOUT("spout_metering", "Spray Bar", "spout", "fluid/fill",
                "Sweep a Spout over a row of Depots, put out fires, or water crops from a train.",
                "Fill an item with your Spout.",
                "Sneak-use a stick on your Spout. Face along up to eight Depots two blocks below.\nPut one item on each. Pay normal fluid per fill. Wait 1s between sweeps.",
                "Sneak-use a blaze rod on your Spout to douse a moving contraption within 6 blocks for 250 mB of water.",
                "Sneak-use a stick at your parked train's station to toggle its Spout.\nWhile you ride, spend 25 mB of tank water per dry crop bed within 4 blocks."),
        DISPATCH("dispatch_clock", "Return Address", "packager", "freight/pack",
                "Prepay a return parcel and send a damaged tool out for replacement or repair.",
                "Pack stock with your Packager.",
                "At an addressed port, sneak-use an empty Package with paper offhand or paper with string offhand.\nStamping spends both items. Sneak-use the stamped box at a Packager with return goods offhand.",
                "Put the repair shop's address on a sign beside the Packager. Seal a damaged tool with your stamp.\nThe parcel requests a replacement. The tool carries your return address.",
                "Anyone can sneak-use your repaired original with paper offhand at a Packager.\nIt goes in a parcel addressed to the Postbox at your train's next stop. Ship it normally."),
        AIR("air_metering", "Backtank Brake", "copper_backtank", "gear/air",
                "Vent a Backtank to brake in midair, catch a ride, or jump off with the machine's speed.",
                "Spend Backtank air underwater or with an air-powered tool.",
                "Use a feather in midair to stop a fall or glide. Costs 10 air per jet. Wait 1s between jets.",
                "Aim at an empty seat on a moving contraption within 8 blocks to match speed and board.",
                "Use the feather while seated to jump away with the contraption's momentum."),
        TRAIN("rail_stoker", "Flag Stop", "track_station", "rail/fuel",
                "Flag down your train, call it to a platform, or send it to the edge of a broken route.",
                "Run your train on fuel from its mounted storage.",
                "Sneak-use red dye on a station to stop your approaching train for 10s.\nNeeds a conductor, a clear platform and a route within 256 blocks. Uses normal train fuel.",
                "Sneak-use green dye at a station to call your idle train. No passengers or running schedule.",
                "Sneak-use a compass at a disconnected station to send your fueled train to the last reachable stop."),
        PRINT("printer_cadence", "Railhead", "schematicannon", "build/paid_shot",
                "Build straight from a docked freight car. Call it back for supplies or lay track as you drive.",
                "Place a block with your Schematicannon using materials and gunpowder.",
                "Sneak-use paper at your docked train's station, then your loaded cannon within 32 blocks and 30s.\nStay within 32 blocks. Pay cargo and gunpowder. Repeat on the cannon to unlink.",
                "Missing blocks call your idle train back with supplies. Needs a conductor and a route up to 256 blocks. Retries every 10s.",
                "Drive forward with Track offhand to extend straight, level track. Costs one matching Track from the lead car per block. No cooldown.");

        final Id id;
        final String name;
        final Id item;
        final String proof;
        final String description;
        final String unlock;
        final String[] ranks;

        Perk(String nameId, String name, String item, String proof, String description, String unlock, String... ranks) {
            id = Id.of("auram", "creationist/" + nameId);
            this.name = name;
            this.item = Id.of("create", item);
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
            registrar.adaptation(SKILL, perk.id, () -> new CreationistPerk(perk));
        }
        registrar.messages(messages.build());
        registrar.listener(new Unlocks());
    }

    static int railheadRank(ServerPlayer player) {
        return rank(player, Perk.PRINT);
    }

    private static boolean available(ServerPlayer player, Perk perk) {
        return LegacyUnlocks.eligible(player, perk.id, CreationistProgress.has(player, perk.proof));
    }

    static int rank(ServerPlayer player, Perk power) {
        if (!GameplaySkillXp.eligible(player) || !player.isAlive() || !player.mayBuild()
                || !available(player, power)) return 0;
        var profile = AuramAdapt.profile(player);
        if (profile == null || !AuramSkills.permits(profile, SKILL)) return 0;
        int learned = profile.skill(SKILL).adaptations().getOrDefault(power.id, 0);
        return AdaptApi.content().adaptation(power.id)
                .map(perk -> Math.min(Math.min(3, learned), perk.getActiveLevel(profile.player()))).orElse(0);
    }

    static boolean access(ServerPlayer player, Perk power, BlockPos pos, boolean place) {
        var profile = AuramAdapt.profile(player);
        if (profile == null) return false;
        var ref = profile.player();
        Loc target = new Loc(ref.world(), pos.getX(), pos.getY(), pos.getZ());
        return AdaptApi.content().adaptation(power.id)
                .map(perk -> place ? perk.getActiveBlockPlaceLevel(ref, target) : perk.getActiveInteractLevel(ref, target))
                .orElse(0) > 0;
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

    private static final class CreationistPerk extends SimpleAdaptation<RankedConfig> {
        private final Perk perk;

        private CreationistPerk(Perk perk) {
            super(perk.id);
            this.perk = perk;
            registerConfiguration(RankedConfig.class);
            setIcon(Icon.item(perk.item).sprite(Id.of("auram", "gui/adaptation/" + perk.id.path())));
        }

        @Override
        public void addStats(int level, StatLines lines) {
            lines.addLore(perk.unlock);
            if (perk != Perk.DISPATCH) lines.addLore("Hold a Create Wrench in your offhand" + (perk == Perk.PRINT ? " to link or unlink." : "."));
            for (int index = 0; index < Math.min(3, Math.max(1, level)); index++) {
                String[] text = perk.ranks[index].split("\n");
                lines.addLore("I".repeat(index + 1) + ": " + text[0]);
                for (int row = 1; row < text.length; row++) lines.addLore(text[row]);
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
