package compiler.pec;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import compiler.CompilerContext;
import compiler.intermediate.Label;
import compiler.intermediate.Procedure;
import compiler.intermediate.Temporal;
import compiler.intermediate.Value;
import compiler.intermediate.Variable;
import compiler.lexical.Token;
import compiler.semantic.symbol.SymbolConstant;
import compiler.semantic.symbol.SymbolFunction;
import compiler.semantic.symbol.SymbolParameter;
import compiler.semantic.symbol.SymbolProcedure;
import compiler.semantic.symbol.SymbolVariable;
import compiler.semantic.type.TypeFunction;
import compiler.semantic.type.TypeProcedure;
import compiler.semantic.type.TypeRecord;
import compiler.semantic.type.TypeSimple;

import es.uned.lsi.compiler.intermediate.IntermediateCodeBuilder;
import es.uned.lsi.compiler.intermediate.LabelFactory;
import es.uned.lsi.compiler.intermediate.LabelIF;
import es.uned.lsi.compiler.intermediate.OperandIF;
import es.uned.lsi.compiler.intermediate.QuadrupleIF;
import es.uned.lsi.compiler.intermediate.TemporalFactory;
import es.uned.lsi.compiler.intermediate.TemporalIF;
import es.uned.lsi.compiler.semantic.ScopeIF;
import es.uned.lsi.compiler.semantic.ScopeManagerIF;
import es.uned.lsi.compiler.semantic.SemanticErrorManager;
import es.uned.lsi.compiler.semantic.symbol.SymbolIF;
import es.uned.lsi.compiler.semantic.type.TypeIF;

/**
 * Semantic actions for the Ada-like compiler.
 * Called from grammar rules in parser.cup.
 */
public class AccionesSemanticas
{
    private final ScopeManagerIF       scopeManager;
    private final SemanticErrorManager semanticErrorManager;

    // Cached primitive types
    private TypeIF typeInteger;
    private TypeIF typeBoolean;

    // State for record type declarations
    private TypeRecord currentRecord;

    // Accumulated parameter names for the current parameter group
    private final List<String>  currentParamNames = new ArrayList<> ();
    // Accumulated parameter types/flags for the current subprogram
    private final List<TypeIF>  currentParamTypes = new ArrayList<> ();
    private final List<Boolean> currentParamOut   = new ArrayList<> ();

    // Return type of the enclosing function (for RETURN statement checks)
    private TypeIF currentFunctionReturnType;

    // Stack of scope names for verifying END <name> matches
    private final Deque<String>  scopeNameStack  = new ArrayDeque<> ();
    // Stack of parent scopes (saved before opening child scopes for subprograms)
    private final Deque<ScopeIF> parentScopeStack = new ArrayDeque<> ();
    // Stack of subprogram tokens (for registrar methods that run after scope is opened)
    private final Deque<Token>   subprogramTokenStack = new ArrayDeque<> ();

    // -----------------------------------------------------------------------
    // Intermediate code generation infrastructure
    // -----------------------------------------------------------------------

    private IntermediateCodeBuilder builder;
    private LabelFactory            labelFactory;
    private TemporalFactory         temporalFactory;

    // Stack of "test" labels for nested while loops
    private final Deque<LabelIF> whileTestLabelStack = new ArrayDeque<> ();
    // Stack of "end" labels for nested while loops
    private final Deque<LabelIF> whileEndLabelStack  = new ArrayDeque<> ();
    // Stack of "else/end" labels for nested if statements
    private final Deque<LabelIF> ifElseLabelStack    = new ArrayDeque<> ();
    // Stack of "end" labels for nested if-else statements
    private final Deque<LabelIF> ifEndLabelStack     = new ArrayDeque<> ();

    // Maps function/procedure name -> its body scope (for Phase 3 param binding)
    private final Map<String, ScopeIF> funcScopes = new HashMap<> ();

    public AccionesSemanticas ()
    {
        scopeManager         = CompilerContext.getScopeManager ();
        semanticErrorManager = CompilerContext.getSemanticErrorManager ();
    }

    // -----------------------------------------------------------------------
    // Global type access
    // -----------------------------------------------------------------------

    public TypeIF getTypeInteger () { return typeInteger; }
    public TypeIF getTypeBoolean () { return typeBoolean; }

    // -----------------------------------------------------------------------
    // Global type initialisation
    // -----------------------------------------------------------------------

    private void inicializarTiposGlobales (ScopeIF scope)
    {
        typeInteger = new TypeSimple (scope, "Integer");
        typeBoolean = new TypeSimple (scope, "Boolean");
        scope.getTypeTable ().addType ("Integer", typeInteger);
        scope.getTypeTable ().addType ("Boolean", typeBoolean);
    }

    // -----------------------------------------------------------------------
    // Intermediate code access
    // -----------------------------------------------------------------------

    public List<QuadrupleIF> getIntermediateCode ()
    {
        if (builder == null) return new ArrayList<> ();
        return builder.create ();
    }

    // -----------------------------------------------------------------------
    // AXIOM (main procedure)
    // -----------------------------------------------------------------------

    public void abrirAmbitoPrograma (Token id)
    {
        ScopeIF scope = scopeManager.openScope (id.getLexema ());
        inicializarTiposGlobales (scope);
        builder         = new IntermediateCodeBuilder (scope);
        labelFactory    = new LabelFactory ();
        temporalFactory = new TemporalFactory (scope);
        scopeNameStack.push (id.getLexema ());
    }

    public void cerrarAmbitoPrograma (Token endId)
    {
        checkEndName (endId);
        builder.addQuadruple ("HALT");
        scopeManager.closeScope ();
    }

    // -----------------------------------------------------------------------
    // CONSTANTS
    // -----------------------------------------------------------------------

    public void declararConstanteInt (Token id, Token litToken)
    {
        ScopeIF scope = scopeManager.getCurrentScope ();
        if (scope.getSymbolTable ().containsSymbol (id.getLexema ())) {
            semanticErrorManager.semanticError (
                "Constante ya declarada: " + id.getLexema (), id);
            return;
        }
        int value = 0;
        try {
            value = Integer.parseInt (litToken.getLexema ());
        } catch (NumberFormatException e) {
            semanticErrorManager.semanticError (
                "Literal entero no válido: " + litToken.getLexema (), litToken);
        }
        SymbolConstant sym = new SymbolConstant (scope, id.getLexema (), typeInteger, value);
        scope.getSymbolTable ().addSymbol (id.getLexema (), sym);
    }

    public void declararConstanteBool (Token id, Token litToken)
    {
        ScopeIF scope = scopeManager.getCurrentScope ();
        if (scope.getSymbolTable ().containsSymbol (id.getLexema ())) {
            semanticErrorManager.semanticError (
                "Constante ya declarada: " + id.getLexema (), id);
            return;
        }
        boolean value = litToken.getLexema ().equalsIgnoreCase ("true");
        SymbolConstant sym = new SymbolConstant (scope, id.getLexema (), typeBoolean, value);
        scope.getSymbolTable ().addSymbol (id.getLexema (), sym);
    }

    // -----------------------------------------------------------------------
    // TYPE DECLARATIONS (record)
    // -----------------------------------------------------------------------

    public void iniciarDeclTipo (Token id)
    {
        ScopeIF scope = scopeManager.getCurrentScope ();
        currentRecord = new TypeRecord (scope, id.getLexema ());
    }

    public void agregarCampo (Token id, TypeIF tipoCampo)
    {
        if (currentRecord.getField (id.getLexema ()) != null) {
            semanticErrorManager.semanticError (
                "Campo duplicado en registro: " + id.getLexema (), id);
            return;
        }
        currentRecord.addField (id.getLexema (), tipoCampo);
    }

    public void finalizarDeclTipo ()
    {
        ScopeIF scope = scopeManager.getCurrentScope ();
        if (!scope.getTypeTable ().containsType (currentRecord.getName ())) {
            scope.getTypeTable ().addType (currentRecord.getName (), currentRecord);
        } else {
            semanticErrorManager.semanticError (
                "Tipo ya declarado: " + currentRecord.getName (), null);
        }
        currentRecord = null;
    }

    // -----------------------------------------------------------------------
    // VARIABLES
    // -----------------------------------------------------------------------

    public void declararVariable (Token id, TypeIF tipo)
    {
        ScopeIF scope = scopeManager.getCurrentScope ();
        if (scope.getSymbolTable ().containsSymbol (id.getLexema ())) {
            semanticErrorManager.semanticError (
                "Variable ya declarada: " + id.getLexema (), id);
            return;
        }
        SymbolVariable sym = new SymbolVariable (scope, id.getLexema (), tipo);
        scope.getSymbolTable ().addSymbol (id.getLexema (), sym);
    }

    // -----------------------------------------------------------------------
    // PARAMETERS
    // -----------------------------------------------------------------------

    public void agregarNombreParametro (Token id)
    {
        // Prepend because the grammar is right-recursive: rightmost reduces first
        currentParamNames.add (0, id.getLexema ());
    }

    public void registrarParametros (TypeIF tipo, boolean isOut)
    {
        ScopeIF scope = scopeManager.getCurrentScope ();
        for (String name : currentParamNames) {
            if (scope.getSymbolTable ().containsSymbol (name)) {
                semanticErrorManager.semanticError (
                    "Parámetro ya declarado: " + name, null);
            } else {
                SymbolParameter sym = new SymbolParameter (scope, name, tipo, isOut);
                scope.getSymbolTable ().addSymbol (name, sym);
            }
            currentParamTypes.add (tipo);
            currentParamOut.add (isOut);
        }
        currentParamNames.clear ();
    }

    // -----------------------------------------------------------------------
    // FUNCTIONS
    // -----------------------------------------------------------------------

    public void abrirAmbitoFuncion (Token id)
    {
        parentScopeStack.push (scopeManager.getCurrentScope ());
        subprogramTokenStack.push (id);
        ScopeIF funcScope = scopeManager.openScope (id.getLexema ());
        funcScopes.put (id.getLexema ().toLowerCase (), funcScope);
        scopeNameStack.push (id.getLexema ());
        currentParamTypes.clear ();
        currentParamOut.clear ();
        currentParamNames.clear ();
        // Update temporal factory to the new scope
        temporalFactory = new TemporalFactory (funcScope);
        // Emit the function entry label
        LabelIF entryLabel = labelFactory.create (id.getLexema ());
        builder.addQuadruple ("LABEL", entryLabel);
    }

    public void registrarFuncion (TypeIF returnType)
    {
        Token id = subprogramTokenStack.isEmpty () ? null : subprogramTokenStack.peek ();
        String name = (id != null) ? id.getLexema () : "<unknown>";

        ScopeIF funcScope   = scopeManager.getCurrentScope ();
        ScopeIF parentScope = parentScopeStack.isEmpty () ? funcScope : parentScopeStack.peek ();

        TypeFunction tf = new TypeFunction (funcScope, name);
        for (int i = 0; i < currentParamTypes.size (); i++) {
            tf.addParam (currentParamTypes.get (i), currentParamOut.get (i));
        }
        tf.setReturnType (returnType);

        if (parentScope.getSymbolTable ().containsSymbol (name)) {
            semanticErrorManager.semanticError (
                "Función ya declarada: " + name, id);
        } else {
            SymbolFunction sym = new SymbolFunction (parentScope, name, tf);
            parentScope.getSymbolTable ().addSymbol (name, sym);
        }

        currentFunctionReturnType = returnType;
    }

    public void cerrarAmbitoFuncion (Token endId)
    {
        checkEndName (endId);
        if (!parentScopeStack.isEmpty ()) {
            parentScopeStack.pop ();
        }
        if (!subprogramTokenStack.isEmpty ()) {
            subprogramTokenStack.pop ();
        }
        scopeManager.closeScope ();
        // Restore temporal factory to the enclosing scope
        ScopeIF currentScope = scopeManager.getCurrentScope ();
        if (currentScope != null) {
            temporalFactory = new TemporalFactory (currentScope);
        }
        currentFunctionReturnType = null;
    }

    // -----------------------------------------------------------------------
    // PROCEDURES
    // -----------------------------------------------------------------------

    public void abrirAmbitoProcedimiento (Token id)
    {
        parentScopeStack.push (scopeManager.getCurrentScope ());
        subprogramTokenStack.push (id);
        ScopeIF procScope = scopeManager.openScope (id.getLexema ());
        scopeNameStack.push (id.getLexema ());
        currentParamTypes.clear ();
        currentParamOut.clear ();
        currentParamNames.clear ();
        // Update temporal factory to the new scope
        temporalFactory = new TemporalFactory (procScope);
        // Emit the procedure entry label
        LabelIF entryLabel = labelFactory.create (id.getLexema ());
        builder.addQuadruple ("LABEL", entryLabel);
    }

    public void registrarProcedimiento ()
    {
        Token id = subprogramTokenStack.isEmpty () ? null : subprogramTokenStack.peek ();
        String name = (id != null) ? id.getLexema () : "<unknown>";

        ScopeIF procScope   = scopeManager.getCurrentScope ();
        ScopeIF parentScope = parentScopeStack.isEmpty () ? procScope : parentScopeStack.peek ();

        TypeProcedure tp = new TypeProcedure (procScope, name);
        for (int i = 0; i < currentParamTypes.size (); i++) {
            tp.addParam (currentParamTypes.get (i), currentParamOut.get (i));
        }

        if (parentScope.getSymbolTable ().containsSymbol (name)) {
            semanticErrorManager.semanticError (
                "Procedimiento ya declarado: " + name, id);
        } else {
            SymbolProcedure sym = new SymbolProcedure (parentScope, name, tp);
            parentScope.getSymbolTable ().addSymbol (name, sym);
        }
    }

    public void cerrarAmbitoProcedimiento (Token endId)
    {
        checkEndName (endId);
        if (!parentScopeStack.isEmpty ()) {
            parentScopeStack.pop ();
        }
        if (!subprogramTokenStack.isEmpty ()) {
            subprogramTokenStack.pop ();
        }
        scopeManager.closeScope ();
        // Restore temporal factory to the enclosing scope
        ScopeIF currentScope = scopeManager.getCurrentScope ();
        if (currentScope != null) {
            temporalFactory = new TemporalFactory (currentScope);
        }
    }

    // -----------------------------------------------------------------------
    // TYPE RESOLUTION
    // -----------------------------------------------------------------------

    public TypeIF resolverTipo (Token id)
    {
        TypeIF tipo = scopeManager.searchType (id.getLexema ());
        if (tipo == null) {
            semanticErrorManager.semanticError (
                "Tipo no declarado: " + id.getLexema (), id);
            return typeInteger; // fallback
        }
        return tipo;
    }

    // -----------------------------------------------------------------------
    // EXPRESSION OPERANDS — return ExprInfo with type + place
    // -----------------------------------------------------------------------

    public ExprInfo getExprIntLiteral (Token tok)
    {
        int val = 0;
        try {
            val = Integer.parseInt (tok.getLexema ());
        } catch (NumberFormatException e) {
            semanticErrorManager.semanticError (
                "Literal entero no válido: " + tok.getLexema (), tok);
        }
        return new ExprInfo (typeInteger, new Value (val));
    }

    public ExprInfo getExprBoolLiteral (Token tok)
    {
        boolean val = tok.getLexema ().equalsIgnoreCase ("true");
        return new ExprInfo (typeBoolean, new Value (val));
    }

    public ExprInfo getExprStringLiteral (Token tok)
    {
        // type == null signals "string literal" to emitirPutLine
        return new ExprInfo (null, new Value (tok.getLexema ()));
    }

    public ExprInfo getTipoIdentificador (Token id)
    {
        SymbolIF sym = scopeManager.searchSymbol (id.getLexema ());
        if (sym == null) {
            semanticErrorManager.semanticError (
                "Identificador no declarado: " + id.getLexema (), id);
            return new ExprInfo (typeInteger, new Value (0));
        }
        // For constants: inline the compile-time value
        if (sym instanceof SymbolConstant) {
            Object val = ((SymbolConstant) sym).getValue ();
            return new ExprInfo (sym.getType (), new Value (val));
        }
        // For variables / parameters
        return new ExprInfo (sym.getType (),
                             new Variable (id.getLexema (), sym.getScope ()));
    }

    public ExprInfo getTipoAccesoRegistro (Token recId, Token fieldId)
    {
        SymbolIF sym = scopeManager.searchSymbol (recId.getLexema ());
        if (sym == null) {
            semanticErrorManager.semanticError (
                "Identificador no declarado: " + recId.getLexema (), recId);
            return new ExprInfo (typeInteger, new Value (0));
        }
        TypeIF tipo = sym.getType ();
        if (!(tipo instanceof TypeRecord)) {
            semanticErrorManager.semanticError (
                "El identificador no es de tipo registro: " + recId.getLexema (), recId);
            return new ExprInfo (typeInteger, new Value (0));
        }
        TypeRecord rec = (TypeRecord) tipo;
        TypeIF campoTipo = rec.getField (fieldId.getLexema ());
        if (campoTipo == null) {
            semanticErrorManager.semanticError (
                "Campo no existe en el registro: " + fieldId.getLexema (), fieldId);
            return new ExprInfo (typeInteger, new Value (0));
        }
        // Emit a GETFIELD quadruple:  temp := recVar . fieldName
        TemporalIF temp = temporalFactory.create ();
        Variable recVar = new Variable (recId.getLexema (), sym.getScope ());
        builder.addQuadruple ("GETFIELD", recVar, new Value (fieldId.getLexema ()), temp);
        return new ExprInfo (campoTipo, temp);
    }

    // -----------------------------------------------------------------------
    // EXPRESSIONS — type checking + intermediate code generation
    // -----------------------------------------------------------------------

    public ExprInfo checkOperacionAritmetica (ExprInfo e1, ExprInfo e2, Token tok)
    {
        if (!tiposCompatibles (e1.type, typeInteger) || !tiposCompatibles (e2.type, typeInteger)) {
            semanticErrorManager.semanticError (
                "La operación aritmética requiere operandos Integer", tok);
        }
        TemporalIF temp = temporalFactory.create ();
        String op = tok.getLexema ().equals ("*") ? "MUL" : "SUB";
        builder.addQuadruple (op, e1.place, e2.place, temp);
        return new ExprInfo (typeInteger, temp);
    }

    public ExprInfo checkOperacionRelacional (ExprInfo e1, ExprInfo e2, Token tok)
    {
        if (!tiposCompatibles (e1.type, e2.type)) {
            semanticErrorManager.semanticError (
                "Operandos incompatibles en operación relacional", tok);
        }
        TemporalIF temp = temporalFactory.create ();
        String op = tok.getLexema ().equals (">") ? "GT" : "NE";
        builder.addQuadruple (op, e1.place, e2.place, temp);
        return new ExprInfo (typeBoolean, temp);
    }

    public ExprInfo checkOperacionLogica (ExprInfo e1, ExprInfo e2, Token tok)
    {
        if (!tiposCompatibles (e1.type, typeBoolean) || !tiposCompatibles (e2.type, typeBoolean)) {
            semanticErrorManager.semanticError (
                "La operación lógica (and) requiere operandos Boolean", tok);
        }
        TemporalIF temp = temporalFactory.create ();
        builder.addQuadruple ("AND", e1.place, e2.place, temp);
        return new ExprInfo (typeBoolean, temp);
    }

    public ExprInfo checkLlamadaSubprograma (Token id, List argInfos)
    {
        SymbolIF sym = scopeManager.searchSymbol (id.getLexema ());
        if (sym == null) {
            semanticErrorManager.semanticError (
                "Subprograma no declarado: " + id.getLexema (), id);
            return new ExprInfo (typeInteger, new Value (0));
        }

        // Extract type list for semantic check
        List<TypeIF> argTypes = new ArrayList<> ();
        for (Object o : argInfos) {
            argTypes.add (((ExprInfo) o).type);
        }

        if (sym instanceof SymbolFunction) {
            TypeFunction tf = (TypeFunction) sym.getType ();
            verificarArgumentos (id, argTypes, tf.getParamTypes ());

            // Code gen: bind actual args to formal params via COPY, then CALL
            emitParamBindings (id.getLexema (), argInfos);
            TemporalIF result = temporalFactory.create ();
            ScopeIF procScope = sym.getScope ();
            Procedure proc = new Procedure (id.getLexema (), procScope);
            builder.addQuadruple ("CALL", proc, result);

            TypeIF retType = tf.getReturnType () != null ? tf.getReturnType () : typeInteger;
            return new ExprInfo (retType, result);

        } else if (sym instanceof SymbolProcedure) {
            TypeProcedure tp = (TypeProcedure) sym.getType ();
            verificarArgumentos (id, argTypes, tp.getParamTypes ());

            // Code gen: bind actual args to formal params via COPY, then CALL
            emitParamBindings (id.getLexema (), argInfos);
            ScopeIF procScope = sym.getScope ();
            Procedure proc = new Procedure (id.getLexema (), procScope);
            builder.addQuadruple ("CALL", proc);
            return new ExprInfo (typeInteger, new Value (0)); // procedures return no value

        } else {
            semanticErrorManager.semanticError (
                "El identificador no es un subprograma: " + id.getLexema (), id);
            return new ExprInfo (typeInteger, new Value (0));
        }
    }

    /**
     * Emits PARAM quadruples to push actual arguments to the stack.
     */
    private void emitParamBindings (String funcName, java.util.List argInfos)
    {
        for (int i = 0; i < argInfos.size (); i++) {
            builder.addQuadruple ("PARAM", ((ExprInfo) argInfos.get (i)).place);
        }
    }

    // -----------------------------------------------------------------------
    // STATEMENTS — verification + code generation
    // -----------------------------------------------------------------------

    public void verificarAsignacion (ExprInfo r, ExprInfo e, Token tok)
    {
        if (!tiposCompatibles (r.type, e.type)) {
            semanticErrorManager.semanticError (
                "Tipos incompatibles en asignación: " + typeName (r.type) +
                " := " + typeName (e.type), tok);
        }
        // Emit  COPY  e.place  ->  r.place
        builder.addQuadruple ("COPY", e.place, null, r.place);
    }

    public void checkRetorno (ExprInfo e, Token tok)
    {
        if (currentFunctionReturnType != null &&
            !tiposCompatibles (currentFunctionReturnType, e.type)) {
            semanticErrorManager.semanticError (
                "Tipo de retorno incorrecto: se esperaba " +
                typeName (currentFunctionReturnType) + " pero se obtuvo " +
                typeName (e.type), tok);
        }
        builder.addQuadruple ("RETURN", e.place);
    }

    public void checkCondicionBooleana (TypeIF tipo, Token tok)
    {
        if (!tiposCompatibles (tipo, typeBoolean)) {
            semanticErrorManager.semanticError (
                "La condición debe ser de tipo Boolean", tok);
        }
    }

    // -----------------------------------------------------------------------
    // PUT_LINE
    // -----------------------------------------------------------------------

    public void emitirPutLine (ExprInfo p)
    {
        if (p == null || p.place == null) return;
        if (p.type == null) {
            // String literal
            builder.addQuadruple ("WRSTR", p.place);
        } else if (tiposCompatibles (p.type, typeBoolean)) {
            builder.addQuadruple ("WRITB", p.place);
        } else {
            builder.addQuadruple ("WRINT", p.place);
        }
    }

    // -----------------------------------------------------------------------
    // IF control flow
    // -----------------------------------------------------------------------

    /**
     * Called after parsing "IF expr" — emits IFF jump to an else/end label.
     */
    public void iniciarIf (ExprInfo e, Token tok)
    {
        checkCondicionBooleana (e.type, tok);
        LabelIF lElse = labelFactory.create ();
        ifElseLabelStack.push (lElse);
        // If condition is false, jump to else/end
        builder.addQuadruple ("IFF", e.place, lElse);
    }

    /**
     * Called at "END IF" with no ELSE — emits the else/end label.
     */
    public void finalizarIf ()
    {
        LabelIF lElse = ifElseLabelStack.pop ();
        builder.addQuadruple ("LABEL", lElse);
    }

    /**
     * Called just before ELSE — emits GOTO end, then the else label.
     */
    public void iniciarElse ()
    {
        LabelIF lEnd  = labelFactory.create ();
        LabelIF lElse = ifElseLabelStack.pop ();
        ifEndLabelStack.push (lEnd);
        builder.addQuadruple ("GOTO", lEnd);
        builder.addQuadruple ("LABEL", lElse);
    }

    /**
     * Called at "END IF" when there was an ELSE — emits the end label.
     */
    public void finalizarIfElse ()
    {
        LabelIF lEnd = ifEndLabelStack.pop ();
        builder.addQuadruple ("LABEL", lEnd);
    }

    // -----------------------------------------------------------------------
    // WHILE control flow
    // -----------------------------------------------------------------------

    /**
     * Called before evaluating the while condition — emits the test label.
     */
    public void preIniciarWhile ()
    {
        LabelIF lTest = labelFactory.create ();
        whileTestLabelStack.push (lTest);
        builder.addQuadruple ("LABEL", lTest);
    }

    /**
     * Called after the while condition is evaluated — emits IFF to end label.
     */
    public void posIniciarWhile (ExprInfo e)
    {
        checkCondicionBooleana (e.type, null);
        LabelIF lEnd = labelFactory.create ();
        whileEndLabelStack.push (lEnd);
        builder.addQuadruple ("IFF", e.place, lEnd);
    }

    /**
     * Called at "END LOOP" — emits GOTO test and the end label.
     */
    public void finalizarWhile ()
    {
        LabelIF lEnd  = whileEndLabelStack.pop ();
        LabelIF lTest = whileTestLabelStack.pop ();
        builder.addQuadruple ("GOTO", lTest);
        builder.addQuadruple ("LABEL", lEnd);
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private boolean tiposCompatibles (TypeIF t1, TypeIF t2)
    {
        if (t1 == null || t2 == null) return true; // lenient on nulls
        if (t1 == t2) return true;
        // Fallback: compare by name (case-insensitive)
        String n1 = t1.getName ();
        String n2 = t2.getName ();
        if (n1 != null && n2 != null) {
            return n1.equalsIgnoreCase (n2);
        }
        return false;
    }

    private String typeName (TypeIF t)
    {
        if (t == null) return "null";
        String name = t.getName ();
        return name != null ? name : t.getClass ().getSimpleName ();
    }

    private void checkEndName (Token endId)
    {
        if (!scopeNameStack.isEmpty ()) {
            String openName = scopeNameStack.pop ();
            if (endId != null && !openName.equalsIgnoreCase (endId.getLexema ())) {
                semanticErrorManager.semanticError (
                    "El nombre de cierre '" + endId.getLexema () +
                    "' no coincide con '" + openName + "'", endId);
            }
        }
    }

    private void verificarArgumentos (Token id, List<TypeIF> argTypes, List<TypeIF> paramTypes)
    {
        int argCount   = argTypes == null ? 0 : argTypes.size ();
        int paramCount = paramTypes == null ? 0 : paramTypes.size ();
        if (argCount != paramCount) {
            semanticErrorManager.semanticError (
                "Número de argumentos incorrecto en llamada a '" + id.getLexema () +
                "': se esperaban " + paramCount + " pero se pasaron " + argCount, id);
            return;
        }
        for (int i = 0; i < argCount; i++) {
            TypeIF argType   = argTypes.get (i);
            TypeIF paramType = paramTypes.get (i);
            if (!tiposCompatibles (argType, paramType)) {
                semanticErrorManager.semanticError (
                    "Tipo incorrecto en argumento " + (i + 1) +
                    " de llamada a '" + id.getLexema () + "'", id);
            }
        }
    }
}
