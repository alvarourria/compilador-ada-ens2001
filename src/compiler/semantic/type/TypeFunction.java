package compiler.semantic.type;

import es.uned.lsi.compiler.semantic.ScopeIF;
import es.uned.lsi.compiler.semantic.type.TypeIF;

/**
 * Class for TypeFunction.
 */
public class TypeFunction
    extends TypeProcedure
{
    private TypeIF returnType;

    /**
     * Constructor for TypeFunction.
     * @param scope The declaration scope.
     */
    public TypeFunction (ScopeIF scope)
    {
        super (scope);
    }

    /**
     * Constructor for TypeFunction.
     * @param scope The declaration scope
     * @param name The name of the function.
     */
    public TypeFunction (ScopeIF scope, String name)
    {
        super (scope, name);
    }

    /**
     * Sets the return type.
     * @param returnType The return type.
     */
    public void setReturnType (TypeIF returnType)
    {
        this.returnType = returnType;
    }

    /**
     * Returns the return type.
     * @return the return TypeIF.
     */
    public TypeIF getReturnType ()
    {
        return returnType;
    }

    /**
     * Returns the size of the type.
     * @return the size of the type.
     */
    @Override
    public int getSize ()
    {
        return 1;
    }
}
