package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auramtechprogression.compat.integrator.IntegratorAdaptations.Perk;
import art.arcane.auramtechprogression.mixin.integrator.CircuitSurveyReadingAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.cyclops.cyclopscore.datastructure.DimPos;
import org.cyclops.integrateddynamics.GeneralConfig;
import org.cyclops.integrateddynamics.RegistryEntries;
import org.cyclops.integrateddynamics.api.block.IVariableContainer;
import org.cyclops.integrateddynamics.api.evaluate.variable.IValue;
import org.cyclops.integrateddynamics.api.evaluate.variable.ValueDeseralizationContext;
import org.cyclops.integrateddynamics.api.item.IAspectVariableFacade;
import org.cyclops.integrateddynamics.api.item.IOperatorVariableFacade;
import org.cyclops.integrateddynamics.api.item.IValueTypeVariableFacade;
import org.cyclops.integrateddynamics.api.item.IVariableFacade;
import org.cyclops.integrateddynamics.api.network.IEnergyNetwork;
import org.cyclops.integrateddynamics.api.network.INetwork;
import org.cyclops.integrateddynamics.api.network.IPartNetworkElement;
import org.cyclops.integrateddynamics.api.network.IPositionedNetworkElement;
import org.cyclops.integrateddynamics.api.part.IPartContainer;
import org.cyclops.integrateddynamics.api.part.aspect.IAspectRead;
import org.cyclops.integrateddynamics.api.part.read.IPartStateReader;
import org.cyclops.integrateddynamics.capability.variablecontainer.VariableContainerConfig;
import org.cyclops.integrateddynamics.core.helper.NetworkHelpers;
import org.cyclops.integrateddynamics.core.helper.PartHelpers;
import org.cyclops.integrateddynamics.core.part.PartStateActiveVariableBase;
import org.cyclops.integrateddynamics.network.VariablestoreNetworkElement;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class CircuitSurvey {
    private static final int MAX_ELEMENTS = 256;
    private final ServerPlayer player;
    private final BlockPos origin;
    private final Predicate<BlockPos> access;
    private final Map<Integer, IVariableFacade> cards = new HashMap<>();
    private final Set<Integer> ambiguous = new HashSet<>();
    private final Map<Integer, IPartStateReader<?>> readers = new HashMap<>();
    private final Map<Integer, BlockPos> sources = new HashMap<>();

    private CircuitSurvey(ServerPlayer player, BlockPos origin, Perk perk) {
        this.player = player;
        this.origin = origin;
        this.access = IntegratorAdaptations.access(player, perk);
    }

    static void inspect(ServerPlayer player, BlockPos pos, Direction face, int rank) {
        var survey = new CircuitSurvey(player, pos, Perk.SURVEY);
        PartHelpers.getPartContainer(player.level(), pos, face).ifPresent(container -> survey.inspect(container, face, rank));
    }

    static CircuitReplay.Sample sample(ServerPlayer player, BlockPos pos, Perk perk, int id, IVariableFacade held) {
        var network = NetworkHelpers.getNetwork(player.level(), pos, null).orElse(null);
        if (network == null || network.isKilled() || !network.isInitialized() || network.getElements().size() > MAX_ELEMENTS) return null;
        var survey = new CircuitSurvey(player, pos, perk);
        survey.index(network, true);
        var root = held != null ? held : survey.cards.get(id);
        if (root == null || survey.ambiguous.contains(id) || !root.isValid()) return null;
        return survey.capture(root).sample(survey.sources);
    }

    private CircuitReplay capture(IVariableFacade root) {
        return CircuitReplay.capture(root, id -> ambiguous.contains(id) ? null : cards.get(id), this::lastReading);
    }

    private void inspect(IPartContainer container, Direction face, int rank) {
        var attached = new EnumMap<Direction, IVariableFacade>(Direction.class);
        if (!container.hasParts()) player.sendSystemMessage(Component.translatable("auram.integrator.survey.none"));
        container.getParts().forEach((side, part) -> {
            var state = container.getPartState(side);
            if (state == null) return;
            var line = Component.translatable("auram.integrator.survey.part", side.getSerializedName(),
                    Component.translatable(part.getTranslationKey()));
            int interval = state.getUpdateInterval();
            var settings = interval == 1 ? Component.literal(" [channel " + state.getChannel() + ", update every tick]")
                    : Component.translatable("auram.integrator.survey.settings", state.getChannel(), interval);
            line.append(settings.withStyle(ChatFormatting.GRAY));
            if (rank >= 2 && state instanceof PartStateActiveVariableBase<?> active) {
                var inventory = active.getInventory();
                for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                    var stack = inventory.getItem(slot);
                    if (!stack.is(RegistryEntries.ITEM_VARIABLE)) continue;
                    var card = RegistryEntries.ITEM_VARIABLE.getVariableFacade(ValueDeseralizationContext.of(player.level()), stack);
                    if (card.isValid()) {
                        attached.put(side, card);
                        line.append("  #" + card.getId());
                    }
                    break;
                }
            }
            player.sendSystemMessage(line);
        });
        var network = NetworkHelpers.getNetwork(player.level(), origin, face).orElse(null);
        if (network == null || network.isKilled() || !network.isInitialized()) {
            player.sendSystemMessage(Component.literal("This cable has no active grid."));
            return;
        }
        boolean bounded = network.getElements().size() <= MAX_ELEMENTS;
        boolean complete = bounded && index(network, rank >= 2);
        if (complete) {
            int rate = GeneralConfig.energyConsumptionMultiplier == 0 ? 0
                    : NetworkHelpers.getEnergyNetwork(network).map(IEnergyNetwork::getConsumptionRate).orElse(-1);
            player.sendSystemMessage(Component.literal(network.getElements().size() + " connected parts and blocks. "
                    + (rate < 0 ? "Grid upkeep unavailable." : "Grid upkeep: " + rate + " FE per full update.")));
        } else {
            player.sendSystemMessage(Component.literal("Can't see the whole grid. Total upkeep unavailable."));
        }
        if (rank < 2) return;
        if (!bounded) {
            player.sendSystemMessage(Component.literal("Trace up to " + MAX_ELEMENTS + " parts and blocks on one grid."));
            return;
        }
        var card = IntegratorControls.offhand(player);
        var root = card instanceof IOperatorVariableFacade ? card : attached.size() == 1
                ? attached.values().iterator().next() : attached.get(face);
        if (root == null || !root.isValid()) {
            player.sendSystemMessage(Component.literal("Tap the face with a card, or hold an operator card in your off hand."));
            return;
        }
        var replay = capture(root);
        replay.report(player::sendSystemMessage, rank, card instanceof IValueTypeVariableFacade<?> constant ? constant.getValue() : null);
    }

    private boolean nearby(DimPos pos) {
        return pos.getLevelKey().equals(player.level().dimension()) && pos.getBlockPos().closerThan(origin, 64)
                && access.test(pos.getBlockPos());
    }

    private boolean index(INetwork network, boolean trace) {
        boolean complete = true;
        for (var element : network.getElements()) {
            if (!(element instanceof IPositionedNetworkElement located) || !nearby(located.getPosition()) || !element.isLoaded()) {
                complete = false;
                continue;
            }
            var pos = located.getPosition().getBlockPos();
            if (element instanceof IPartNetworkElement<?, ?> part) {
                var container = PartHelpers.getPartContainer(player.level(), pos, part.getSide()).orElse(null);
                if (container == null || container.getPart(part.getSide()) != part.getPart()) {
                    complete = false;
                    continue;
                }
                var state = container.getPartState(part.getSide());
                if (state == null) {
                    complete = false;
                    continue;
                }
                if (!trace) continue;
                if (state instanceof IPartStateReader<?> reader) readers.put(reader.getId(), reader);
                container.getCapability(VariableContainerConfig.CAPABILITY, part.getSide()).ifPresent(this::indexCards);
            } else if (trace && element instanceof VariablestoreNetworkElement) {
                var store = player.level().getBlockEntity(pos);
                if (store != null) store.getCapability(VariableContainerConfig.CAPABILITY).ifPresent(this::indexCards);
            }
        }
        return complete;
    }

    private void indexCards(IVariableContainer container) {
        container.getVariableCache().forEach((id, card) -> {
            var existing = cards.putIfAbsent(id, card);
            if (existing == null || existing == card) return;
            if (existing instanceof IAspectVariableFacade first && card instanceof IAspectVariableFacade second
                    && first.getPartId() == second.getPartId() && first.getAspect() == second.getAspect()) return;
            if (existing instanceof IOperatorVariableFacade first && card instanceof IOperatorVariableFacade second
                    && first.getOperator() == second.getOperator() && java.util.Arrays.equals(first.getVariableIds(), second.getVariableIds())) return;
            ambiguous.add(id);
        });
    }

    private IValue lastReading(IAspectVariableFacade card) {
        var reader = readers.get(card.getPartId());
        if (reader == null || !(card.getAspect() instanceof IAspectRead<?, ?> aspect)) return null;
        var variable = reader.getVariable(aspect);
        if (!(variable instanceof CircuitSurveyReadingAccessor cached) || !nearby(variable.getTarget().getTarget().getPos())) return null;
        sources.put(card.getId(), variable.getTarget().getCenter().getPos().getBlockPos());
        return cached.auram$lastReading();
    }
}
