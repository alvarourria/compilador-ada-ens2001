package compiler.semantic.type;

import java.util.ArrayList;
import java.util.List;

import es.uned.lsi.compiler.semantic.ScopeIF;
import es.uned.lsi.compiler.semantic.type.TypeBase;
import es.uned.lsi.compiler.semantic.type.TypeIF;

/**
 * Class for TypeProcedure.
 */
public class TypeProcedure
    extends TypeBase
{
    private List<TypeIF>  paramTypes = new ArrayList<> ();
    private List<Boolean> paramOut   = new ArrayList<> ();

    /**
     * Constructor for TypeProcedure.
     * @param scope The declaration scope.
     */
    public TypeProcedure (ScopeIF scope)
    {
        super (scope);
    }

    /**
     * Constructor for TypeProcedure.
     * @param scope The declaration scope
     * @param name The name of the procedure.
     */
    public TypeProcedure (ScopeIF scope, String name)
    {
        super (scope, name);
    }

    /**
     * Adds a parameter type and out flag.
     * @param type  The parameter type.
     * @param isOut Whether the parameter is an out parameter.
     */
    public void addParam (TypeIF type, boolean isOut)
    {
        paramTypes.add (type);
        paramOut.add (isOut);
    }

    /**
     * Returns the list of parameter types.
     * @return list of TypeIF.
     */
    public List<TypeIF> getParamTypes ()
    {
        return paramTypes;
    }

    /**
     * Returns the list of out flags for each parameter.
     * @return list of Boolean.
     */
    public List<Boolean> getParamOut ()
    {
        return paramOut;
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
