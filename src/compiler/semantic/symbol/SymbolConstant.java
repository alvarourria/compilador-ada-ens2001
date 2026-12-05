package compiler.semantic.symbol;

import es.uned.lsi.compiler.semantic.ScopeIF;
import es.uned.lsi.compiler.semantic.symbol.SymbolBase;
import es.uned.lsi.compiler.semantic.type.TypeIF;

/**
 * Class for SymbolConstant.
 */
public class SymbolConstant
    extends SymbolBase
{
    private Object value;

    /**
     * Constructor for SymbolConstant.
     * @param scope The declaration scope.
     * @param name The symbol name.
     * @param type The symbol type.
     */
    public SymbolConstant (ScopeIF scope,
                           String name,
                           TypeIF type)
    {
        super (scope, name, type);
    }

    /**
     * Constructor for SymbolConstant with value.
     * @param scope The declaration scope.
     * @param name The symbol name.
     * @param type The symbol type.
     * @param value The constant value (Integer or Boolean).
     */
    public SymbolConstant (ScopeIF scope,
                           String name,
                           TypeIF type,
                           Object value)
    {
        super (scope, name, type);
        this.value = value;
    }

    /**
     * Returns the constant value.
     * @return the value (Integer or Boolean).
     */
    public Object getValue ()
    {
        return value;
    }
}
