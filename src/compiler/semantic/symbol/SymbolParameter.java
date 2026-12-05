package compiler.semantic.symbol;

import es.uned.lsi.compiler.semantic.ScopeIF;
import es.uned.lsi.compiler.semantic.symbol.SymbolBase;
import es.uned.lsi.compiler.semantic.type.TypeIF;

/**
 * Class for SymbolParameter.
 */
public class SymbolParameter
    extends SymbolBase
{
    private boolean isOut;

    /**
     * Constructor for SymbolParameter.
     * @param scope The declaration scope.
     * @param name The symbol name.
     * @param type The symbol type.
     */
    public SymbolParameter (ScopeIF scope,
                            String name,
                            TypeIF type)
    {
        super (scope, name, type);
        this.isOut = false;
    }

    /**
     * Constructor for SymbolParameter.
     * @param scope The declaration scope.
     * @param name The symbol name.
     * @param type The symbol type.
     * @param isOut Whether the parameter is an out parameter.
     */
    public SymbolParameter (ScopeIF scope,
                            String name,
                            TypeIF type,
                            boolean isOut)
    {
        super (scope, name, type);
        this.isOut = isOut;
    }

    /**
     * Returns whether this is an out parameter.
     * @return true if out parameter.
     */
    public boolean isOut ()
    {
        return isOut;
    }
}
