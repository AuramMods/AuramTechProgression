package art.arcane.auramtechprogression.compat.integrator;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.cyclops.integrateddynamics.api.evaluate.expression.VariableAdapter;
import org.cyclops.integrateddynamics.api.evaluate.variable.IValueType;
import org.cyclops.integrateddynamics.api.evaluate.variable.IVariable;
import org.cyclops.integrateddynamics.api.evaluate.variable.ValueDeseralizationContext;
import org.cyclops.integrateddynamics.api.item.IVariableFacadeHandler;
import org.cyclops.integrateddynamics.api.network.IPartNetwork;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeBoolean.ValueBoolean;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypes;
import org.cyclops.integrateddynamics.core.item.ValueTypeVariableFacade;
import org.cyclops.integrateddynamics.core.item.VariableFacadeHandlerRegistry;

import java.util.UUID;

final class PromiseCard extends ValueTypeVariableFacade<ValueBoolean> {
    private static final LoadingCache<UUID, Signal> CHANNELS = CacheBuilder.newBuilder().weakValues().build(new CacheLoader<>() {
        @Override
        public Signal load(UUID job) {
            return new Signal();
        }
    });
    static final Handler HANDLER = new Handler();
    final UUID job;
    private final Signal signal;

    private PromiseCard(int id, UUID job) {
        super(id, ValueTypes.BOOLEAN, ValueBoolean.of(false));
        this.job = job;
        this.signal = CHANNELS.getUnchecked(job);
    }

    static ItemStack write(ItemStack blank, UUID job) {
        var card = new PromiseCard(generateId(), job);
        return VariableFacadeHandlerRegistry.getInstance().writeVariableFacadeItem(blank, card, HANDLER);
    }

    static Signal fire(UUID job) {
        var signal = CHANNELS.getUnchecked(job);
        signal.set(true);
        return signal;
    }

    @Override
    public String getLabel() {
        return "Batch Promise #" + getId();
    }

    @Override
    public ValueBoolean getValue() {
        return signal.getValue();
    }

    @Override
    public IVariable<ValueBoolean> getVariable(IPartNetwork network) {
        return signal;
    }

    static final class Signal extends VariableAdapter<ValueBoolean> {
        private boolean high;

        void set(boolean high) {
            this.high = high;
            invalidate();
        }

        @Override
        public ValueBoolean getValue() {
            return ValueBoolean.of(high);
        }

        @Override
        public IValueType<ValueBoolean> getType() {
            return ValueTypes.BOOLEAN;
        }
    }

    static final class Handler implements IVariableFacadeHandler<PromiseCard> {
        @Override
        public ResourceLocation getUniqueName() {
            return ResourceLocation.fromNamespaceAndPath("auram", "batch_promise");
        }

        @Override
        public PromiseCard getVariableFacade(ValueDeseralizationContext context, int id, CompoundTag tag) {
            return new PromiseCard(id, tag.hasUUID("job") ? tag.getUUID("job") : new UUID(0, 0));
        }

        @Override
        public void setVariableFacade(CompoundTag tag, PromiseCard card) {
            tag.putUUID("job", card.job);
        }
    }
}
