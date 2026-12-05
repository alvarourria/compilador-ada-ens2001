package compiler.semantic.type;

import java.util.LinkedHashMap;
import java.util.Map;

import es.uned.lsi.compiler.semantic.ScopeIF;
import es.uned.lsi.compiler.semantic.type.TypeBase;
import es.uned.lsi.compiler.semantic.type.TypeIF;

/**
 * Class for TypeRecord.
 */
public class TypeRecord
    extends TypeBase
{
    private LinkedHashMap<String, TypeIF> fields = new LinkedHashMap<> ();

    /**
     * Constructor for TypeRecord.
     * @param scope The declaration scope.
     */
    public TypeRecord (ScopeIF scope)
    {
        super (scope);
    }

    /**
     * Constructor for TypeRecord.
     * @param scope The declaration scope.
     * @param name The name of the type.
     */
    public TypeRecord (ScopeIF scope, String name)
    {
        super (scope, name);
    }

    /**
     * Constructor for TypeRecord.
     * @param record The record to copy.
     */
    public TypeRecord (TypeRecord record)
    {
        super (record.getScope (), record.getName ());
    }

    /**
     * Adds a field to the record.
     * @param name The field name.
     * @param type The field type.
     */
    public void addField (String name, TypeIF type)
    {
        fields.put (name, type);
    }

    /**
     * Returns the type of a field by name.
     * @param name The field name.
     * @return the TypeIF of the field, or null if not found.
     */
    public TypeIF getField (String name)
    {
        return fields.get (name);
    }

    /**
     * Returns all fields.
     * @return map of field name to TypeIF.
     */
    public Map<String, TypeIF> getFields ()
    {
        return fields;
    }

    /**
     * Returns the size of the type (sum of all field sizes).
     * @return the size of the type.
     */
    @Override
    public int getSize ()
    {
        int size = 0;
        for (TypeIF field : fields.values ()) {
            size += field.getSize ();
        }
        return size == 0 ? 1 : size;
    }
}
