package compiler.pec;

import es.uned.lsi.compiler.intermediate.OperandIF;
import es.uned.lsi.compiler.semantic.type.TypeIF;

/**
 * Wrapper for the result of evaluating an expression.
 * Carries the static type and the intermediate-code operand (place)
 * that holds the runtime value.
 */
public class ExprInfo
{
    /** Static type of the expression. Null for string literals. */
    public final TypeIF    type;

    /** Intermediate-code operand (Variable, Temporal, Value, …) holding the result. */
    public final OperandIF place;

    public ExprInfo (TypeIF type, OperandIF place)
    {
        this.type  = type;
        this.place = place;
    }
}
