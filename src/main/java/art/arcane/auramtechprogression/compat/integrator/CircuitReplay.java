package art.arcane.auramtechprogression.compat.integrator;

import art.arcane.auramtechprogression.mixin.integrator.CircuitSurveyFunctionAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.cyclops.integrateddynamics.api.evaluate.EvaluationException;
import org.cyclops.integrateddynamics.api.evaluate.expression.VariableAdapter;
import org.cyclops.integrateddynamics.api.evaluate.operator.IOperator;
import org.cyclops.integrateddynamics.api.evaluate.variable.IValue;
import org.cyclops.integrateddynamics.api.evaluate.variable.IValueType;
import org.cyclops.integrateddynamics.api.evaluate.variable.IVariable;
import org.cyclops.integrateddynamics.api.item.IAspectVariableFacade;
import org.cyclops.integrateddynamics.api.item.IOperatorVariableFacade;
import org.cyclops.integrateddynamics.api.item.IValueTypeVariableFacade;
import org.cyclops.integrateddynamics.api.item.IVariableFacade;
import org.cyclops.integrateddynamics.core.evaluate.operator.OperatorBase;
import org.cyclops.integrateddynamics.core.evaluate.operator.Operators;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueHelpers;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeBoolean.ValueBoolean;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeDouble.ValueDouble;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeInteger.ValueInteger;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeLong.ValueLong;
import org.cyclops.integrateddynamics.core.evaluate.variable.ValueTypeString.ValueString;
import org.cyclops.integrateddynamics.core.evaluate.variable.Variable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

final class CircuitReplay {
    private static final int MAX_CARDS = 64;
    private static final List<IOperator> PURE = List.of(
            Operators.ARITHMETIC_ADDITION, Operators.ARITHMETIC_SUBTRACTION, Operators.ARITHMETIC_MULTIPLICATION,
            Operators.ARITHMETIC_DIVISION, Operators.ARITHMETIC_MODULUS, Operators.ARITHMETIC_INCREMENT,
            Operators.ARITHMETIC_DECREMENT, Operators.ARITHMETIC_MINIMUM, Operators.ARITHMETIC_MAXIMUM,
            Operators.DOUBLE_SQRT, Operators.DOUBLE_POW, Operators.NUMBER_CAST_INTEGER, Operators.NUMBER_CAST_LONG,
            Operators.NUMBER_CAST_DOUBLE, Operators.NUMBER_FLOOR, Operators.NUMBER_CEIL, Operators.NUMBER_ROUND,
            Operators.LOGICAL_AND, Operators.LOGICAL_OR, Operators.LOGICAL_NOT, Operators.RELATIONAL_EQUALS,
            Operators.LOGICAL_NAND, Operators.LOGICAL_NOR, Operators.RELATIONAL_NOTEQUALS, Operators.RELATIONAL_GE, Operators.RELATIONAL_LE,
            Operators.RELATIONAL_GT, Operators.RELATIONAL_LT, Operators.GENERAL_CHOICE, Operators.GENERAL_IDENTITY,
            Operators.BINARY_AND, Operators.BINARY_OR, Operators.BINARY_XOR, Operators.BINARY_COMPLEMENT,
            Operators.BINARY_LSHIFT, Operators.BINARY_RSHIFT, Operators.BINARY_RZSHIFT,
            Operators.STRING_LENGTH, Operators.STRING_CONCAT, Operators.STRING_CONTAINS, Operators.STRING_INDEX_OF,
            Operators.STRING_STARTS_WITH, Operators.STRING_ENDS_WITH, Operators.STRING_SUBSTRING);

    private sealed interface Card permits Input, Expression, Unavailable {}
    private record Input(IValue value) implements Card {}
    private record Expression(IOperator operator, List<Integer> inputs) implements Card {}
    private record Unavailable(String message) implements Card {}

    private final int root;
    private final Map<Integer, Card> cards;

    private CircuitReplay(int root, Map<Integer, Card> cards) {
        this.root = root;
        this.cards = Map.copyOf(cards);
    }

    static CircuitReplay capture(IVariableFacade root, IntFunction<IVariableFacade> lookup,
                                 Function<IAspectVariableFacade, IValue> reading) {
        var queue = new ArrayDeque<Integer>();
        var cards = new HashMap<Integer, Card>();
        queue.add(root.getId());
        while (!queue.isEmpty()) {
            int id = queue.removeFirst();
            if (cards.containsKey(id)) continue;
            if (cards.size() == MAX_CARDS) {
                cards.put(root.getId(), new Unavailable("This circuit uses more than " + MAX_CARDS + " cards."));
                break;
            }
            var facade = id == root.getId() ? root : lookup.apply(id);
            Card card = snapshot(facade, reading);
            cards.put(id, card);
            if (card instanceof Expression expression) queue.addAll(expression.inputs());
        }
        return new CircuitReplay(root.getId(), cards);
    }

    private static Card snapshot(IVariableFacade facade, Function<IAspectVariableFacade, IValue> reading) {
        if (facade == null || !facade.isValid()) return new Unavailable("Check the card in a nearby loaded Variable Store.");
        if (facade instanceof IOperatorVariableFacade expression) {
            var operator = expression.getOperator();
            if (PURE.stream().noneMatch(safe -> safe == operator)) {
                return new Unavailable("This operator cannot run in a replay.");
            }
            if (expression.getVariableIds().length != operator.getRequiredInputLength()) {
                return new Unavailable("Wrong number of inputs.");
            }
            return new Expression(operator, Arrays.stream(expression.getVariableIds()).boxed().toList());
        }
        IValue value;
        if (facade instanceof IAspectVariableFacade source) {
            value = reading.apply(source);
            if (value == null) return new Unavailable("No recent reading. Check the Reader and its target.");
        } else if (facade instanceof IValueTypeVariableFacade<?> constant) {
            value = constant.getValue();
        } else {
            return new Unavailable("This card needs a live grid.");
        }
        var copy = scalar(value);
        return copy == null ? new Unavailable("Use numbers, true or false, or short text.") : new Input(copy);
    }

    private static IValue scalar(IValue value) {
        if (value instanceof ValueInteger number) return ValueInteger.of(number.getRawValue());
        if (value instanceof ValueLong number) return ValueLong.of(number.getRawValue());
        if (value instanceof ValueDouble number) return ValueDouble.of(number.getRawValue());
        if (value instanceof ValueBoolean flag) return ValueBoolean.of(flag.getRawValue());
        if (value instanceof ValueString text && text.getRawValue().length() <= 64) return ValueString.of(text.getRawValue());
        return null;
    }

    record Sample(String result, boolean failed, Map<Integer, String> inputs, BlockPos reader) {}

    Sample sample(Map<Integer, BlockPos> sources) {
        var run = new Run();
        var inputs = new TreeMap<Integer, String>();
        cards.forEach((id, card) -> {
            if (card instanceof Input input) inputs.put(id, display(input.value()));
            if (card instanceof Unavailable) inputs.put(id, "unavailable");
        });
        String result;
        boolean failed;
        int focus = root;
        try {
            var value = run.bind(root).getValue();
            result = display(value);
            failed = ValueBoolean.of(false).equals(value);
        } catch (Fault fault) {
            result = fault.path.getString() + ": " + fault.getErrorMessage().getString();
            failed = true;
            focus = fault.card;
        } catch (EvaluationException error) {
            result = error.getErrorMessage().getString();
            failed = true;
        }
        if (failed && cards.get(focus) instanceof Expression expression && (expression.operator() == Operators.ARITHMETIC_DIVISION
                || expression.operator() == Operators.ARITHMETIC_MODULUS)) focus = expression.inputs().get(1);
        var causes = new LinkedHashSet<Integer>();
        dependencies(focus, causes);
        BlockPos reader = null;
        for (int id : run.read) {
            if (!causes.contains(id) || !sources.containsKey(id)) continue;
            if (reader != null && !reader.equals(sources.get(id))) {
                reader = null;
                break;
            }
            reader = sources.get(id);
        }
        return new Sample(result, failed, inputs, reader);
    }

    private void dependencies(int id, LinkedHashSet<Integer> seen) {
        if (seen.add(id) && cards.get(id) instanceof Expression expression) {
            for (int input : expression.inputs()) dependencies(input, seen);
        }
    }

    void report(Consumer<Component> send, int rank, IValue replacement) {
        var original = new Run();
        int focus = root;
        try {
            var result = original.bind(root).getValue();
            send.accept(describe(root).append(" = " + display(result)));
        } catch (Fault fault) {
            focus = fault.card;
            send.accept(Component.literal("Trace: ").append(fault.path).append(": ").append(fault.getErrorMessage()));
        } catch (EvaluationException error) {
            send.accept(error.getErrorMessage());
            return;
        }
        if (!(cards.get(focus) instanceof Expression expression)) return;
        var inputs = expression.inputs().stream().distinct().toList();
        send.accept(Component.literal("Inputs: " + inputs.stream().map(original::describeInput).collect(Collectors.joining(", "))));
        if (rank < 3) return;
        var trial = scalar(replacement);
        if (trial == null) {
            send.accept(Component.literal("To replay, hold a number, true or false, or short text card in your off hand and tap the part."));
            return;
        }
        for (int input : inputs) {
            var replay = new Run();
            replay.bound.put(input, new Variable<>(trial));
            var line = Component.literal("Replay with #" + input + " = " + display(trial) + ": ");
            try {
                line.append("#" + root + " = " + display(replay.bind(root).getValue()));
            } catch (EvaluationException error) {
                line.append(error.getErrorMessage());
            }
            send.accept(line);
        }
    }

    private MutableComponent describe(int id) {
        var name = Component.literal("#" + id);
        if (cards.get(id) instanceof Expression expression) {
            name.append(" ").append(Component.translatable(expression.operator().getTranslationKey()));
        }
        return name;
    }

    private static String display(IValue value) {
        if (value instanceof ValueString text) return "\"" + text.getRawValue().replaceAll("[\\p{Cntrl}§]", " ") + "\"";
        return ValueHelpers.toString(value);
    }

    private final class Fault extends EvaluationException {
        private int card;
        private MutableComponent path;

        private Fault(int id, MutableComponent cause) {
            super(cause);
            this.card = id;
            this.path = describe(id);
        }

        private Fault through(int parent) {
            if (!(cards.get(card) instanceof Expression)) card = parent;
            path = describe(parent).append(" → ").append(path);
            return this;
        }
    }

    private final class Run {
        private final Map<Integer, IVariable<?>> bound = new HashMap<>();
        private final LinkedHashSet<Integer> read = new LinkedHashSet<>();

        private IVariable<?> bind(int id) throws Fault {
            if (bound.containsKey(id)) {
                if (bound.get(id) == null) throw new Fault(id, Component.literal("This card loops back to itself."));
                return bound.get(id);
            }
            bound.put(id, null);
            var card = cards.get(id);
            if (card instanceof Unavailable missing) throw new Fault(id, Component.literal(missing.message()));
            if (card instanceof Input input) {
                bound.put(id, new Variable<>(input.value()) {
                    @Override
                    public IValue getValue() {
                        read.add(id);
                        return input.value();
                    }
                });
            } else if (card instanceof Expression expression) {
                var operator = expression.operator();
                var variables = new IVariable<?>[expression.inputs().size()];
                try {
                    for (int slot = 0; slot < variables.length; slot++) variables[slot] = bind(expression.inputs().get(slot));
                } catch (Fault fault) {
                    throw fault.through(id);
                }
                var error = operator.validateTypes(ValueHelpers.from(variables));
                if (error != null) throw new Fault(id, error);
                bound.put(id, new Calculation(id, operator, variables));
            }
            return bound.get(id);
        }

        private String describeInput(int id) {
            var variable = bound.get(id);
            if (variable instanceof Calculation calculation && calculation.value != null) return "#" + id + " = " + display(calculation.value);
            return cards.get(id) instanceof Input input ? "#" + id + " = " + display(input.value()) : "#" + id;
        }
    }

    private final class Calculation extends VariableAdapter<IValue> {
        private final int id;
        private final IValueType<IValue> type;
        private final OperatorBase.IFunction function;
        private final OperatorBase.SafeVariablesGetter arguments;
        private IValue value;

        @SuppressWarnings("unchecked")
        private Calculation(int id, IOperator operator, IVariable<?>[] variables) {
            this.id = id;
            this.type = operator.getConditionalOutputType(variables);
            this.function = function(operator);
            this.arguments = new OperatorBase.SafeVariablesGetter(variables);
        }

        @Override
        public IValueType<IValue> getType() {
            return type;
        }

        @Override
        public IValue getValue() throws Fault {
            if (value == null) {
                try {
                    value = scalar(function.evaluate(arguments));
                } catch (Fault fault) {
                    throw fault.through(id);
                } catch (EvaluationException error) {
                    throw new Fault(id, error.getErrorMessage());
                } catch (ArithmeticException | IndexOutOfBoundsException error) {
                    throw new Fault(id, Component.literal("Input out of range."));
                }
                if (value == null) throw new Fault(id, Component.literal("Result too large to replay."));
            }
            return value;
        }
    }

    private static OperatorBase.IFunction function(IOperator operator) {
        if (operator == Operators.RELATIONAL_GE || operator == Operators.RELATIONAL_LE) {
            var order = operator == Operators.RELATIONAL_GE ? Operators.RELATIONAL_GT : Operators.RELATIONAL_LT;
            return args -> ValueBoolean.of(test(Operators.RELATIONAL_EQUALS, args) || test(order, args));
        }
        if (operator == Operators.RELATIONAL_NOTEQUALS) return args -> ValueBoolean.of(!test(Operators.RELATIONAL_EQUALS, args));
        if (operator == Operators.LOGICAL_NAND) return args -> ValueBoolean.of(!test(Operators.LOGICAL_AND, args));
        if (operator == Operators.LOGICAL_NOR) return args -> ValueBoolean.of(!test(Operators.LOGICAL_OR, args));
        return ((CircuitSurveyFunctionAccessor) operator).auram$function();
    }

    private static boolean test(IOperator operator, OperatorBase.SafeVariablesGetter args) throws EvaluationException {
        return ((ValueBoolean) function(operator).evaluate(args)).getRawValue();
    }
}
