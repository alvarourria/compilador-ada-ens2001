package compiler.code;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import compiler.semantic.type.TypeSimple;

import es.uned.lsi.compiler.code.ExecutionEnvironmentIF;
import es.uned.lsi.compiler.code.MemoryDescriptorIF;
import es.uned.lsi.compiler.code.RegisterDescriptorIF;
import es.uned.lsi.compiler.intermediate.LabelIF;
import es.uned.lsi.compiler.intermediate.OperandIF;
import es.uned.lsi.compiler.intermediate.ProcedureIF;
import es.uned.lsi.compiler.intermediate.QuadrupleIF;
import es.uned.lsi.compiler.intermediate.TemporalIF;
import es.uned.lsi.compiler.intermediate.ValueIF;
import es.uned.lsi.compiler.intermediate.VariableIF;
import es.uned.lsi.compiler.semantic.ScopeIF;

public class ExecutionEnvironmentEns2001 implements ExecutionEnvironmentIF {

    private final static int MAX_ADDRESS = 65535;
    private final static String[] REGISTERS = {
       ".PC", ".SP", ".SR", ".IX", ".IY", ".A",
       ".R0", ".R1", ".R2", ".R3", ".R4",
       ".R5", ".R6", ".R7", ".R8", ".R9"
    };

    private RegisterDescriptorIF registerDescriptor;
    private MemoryDescriptorIF memoryDescriptor;

    // Gestión de Memoria Global
    private int globalScopeId = -1;
    private int globalNextAddr = 10000;
    private final Map<String, Integer> globalAddrs = new LinkedHashMap<>();

    // Gestión de Memoria de Pila (Subprogramas)
    private boolean inFuncBody = false;
    private final StringBuilder funcBodyBuffer = new StringBuilder();
    private int tmpLbl = 0;
    private int pendingParams = 0;
    private int currentLocalOffset = 1;
    private final Map<String, Integer> localOffsets = new LinkedHashMap<>();

    public ExecutionEnvironmentEns2001() {
        super();
    }

    @Override
    public final int getTypeSize(TypeSimple type) { return 1; }

    @Override
    public final List<String> getRegisters() { return Arrays.asList(REGISTERS); }

    @Override
    public final int getMemorySize() { return MAX_ADDRESS; }

    @Override
    public final RegisterDescriptorIF getRegisterDescriptor() { return registerDescriptor; }

    @Override
    public final MemoryDescriptorIF getMemoryDescriptor() { return memoryDescriptor; }

    @Override
    public final String translate(QuadrupleIF quadruple) {
        String op = quadruple.getOperation();
        OperandIF fst = quadruple.getFirstOperand();
        OperandIF snd = quadruple.getSecondOperand();
        OperandIF res = quadruple.getResult();

        // Capturar el ID del ámbito global en la primera instrucción
        if (globalScopeId == -1) extractGlobalScopeId(quadruple);

        if ("LABEL".equals(op) && res instanceof LabelIF && isFuncLabel(((LabelIF) res).getName())) {
            inFuncBody = true;
        }

        if (inFuncBody) {
            String asm = translateOp(op, fst, snd, res);
            funcBodyBuffer.append(asm).append("\n");
            if ("RETURN".equals(op)) {
                inFuncBody = false;
            }
            return "";
        }

        if ("HALT".equals(op)) {
            // Inicializar la pila al arrancar, luego HALT, y finalmente pegar el buffer de funciones
            return "MOVE #65535, .SP\nMOVE .SP, .IX\nHALT\n" + funcBodyBuffer.toString();
        }

        return translateOp(op, fst, snd, res);
    }

    private void extractGlobalScopeId(QuadrupleIF q) {
        OperandIF[] ops = {q.getFirstOperand(), q.getSecondOperand(), q.getResult()};
        for (OperandIF op : ops) {
            if (op instanceof VariableIF) { globalScopeId = ((VariableIF)op).getScope().getId(); return; }
            if (op instanceof TemporalIF) { globalScopeId = ((TemporalIF)op).getScope().getId(); return; }
        }
    }

    private String translateOp(String op, OperandIF fst, OperandIF snd, OperandIF res) {
        StringBuilder sb = new StringBuilder();

        switch (op) {
            case "LABEL":
                String lbl = ((LabelIF) res).getName();
                sb.append(lbl).append(": NOP");
                if (isFuncLabel(lbl)) {
                    // Prólogo de Función: Registro de Activación
                    sb.append("\nSUB .SP, #1\nMOVE .A, .SP\n"); 
                    sb.append("MOVE .IX, /.SP\n"); // Guardar IX antiguo
                    sb.append("MOVE .SP, .IX\n");  // Nuevo Frame Pointer
                    sb.append("SUB .SP, #100\nMOVE .A, .SP"); // Reservar 100 posiciones locales
                    currentLocalOffset = 1;
                    localOffsets.clear();
                }
                break;

            case "RETURN":
                loadR0(res, sb);
                sb.append("MOVE .R0, .A\n"); 
                // Epílogo de Función: Restaurar Pila
                sb.append("MOVE .IX, .SP\n");
                sb.append("MOVE /.SP, .IX\n"); // Recuperar IX antiguo
                sb.append("ADD .SP, #1\nMOVE .A, .SP\n");
                sb.append("RET");
                break;

            case "PARAM":
                loadR0(res, sb);
                sb.append("SUB .SP, #1\nMOVE .A, .SP\n");
                sb.append("MOVE .R0, /.SP\n"); // Push param
                pendingParams++;
                break;

            case "CALL":
                String funcName = ((ProcedureIF) res).getName();
                sb.append("CALL $L_").append(funcName).append("\n");
                if (pendingParams > 0) {
                    sb.append("ADD .SP, #").append(pendingParams).append("\nMOVE .A, .SP\n");
                    pendingParams = 0;
                }
                if (fst != null) {
                    sb.append("MOVE .A, .R0\n"); // Retorno siempre llega en .A
                    storeR0(fst, sb);
                }
                break;

            case "HALT":
                break;

            case "COPY":
                loadR0(res, sb);
                storeR0(snd, sb);
                break;

            case "ADD":
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("ADD .R0, .R1\nMOVE .A, .R0\n");
                storeR0(snd, sb);
                break;

            case "SUB":
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("SUB .R0, .R1\nMOVE .A, .R0\n");
                storeR0(snd, sb);
                break;

            case "MUL":
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("MUL .R0, .R1\nMOVE .A, .R0\n");
                storeR0(snd, sb);
                break;

            case "DIV":
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("DIV .R0, .R1\nMOVE .A, .R0\n");
                storeR0(snd, sb);
                break;

            case "GT":
                int nGT = tmpLbl++;
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("CMP .R0, .R1\n");
                sb.append("BN $IGT").append(nGT).append("F\n");
                sb.append("BZ $IGT").append(nGT).append("F\n");
                sb.append("MOVE #1, .R0\n");
                storeR0(snd, sb);
                sb.append("BR $IGT").append(nGT).append("E\n");
                sb.append("IGT").append(nGT).append("F: MOVE #0, .R0\n");
                storeR0(snd, sb);
                sb.append("IGT").append(nGT).append("E: NOP");
                break;

            case "LT":
                int nLT = tmpLbl++;
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("CMP .R0, .R1\n");
                sb.append("BN $ILT").append(nLT).append("T\n");
                sb.append("MOVE #0, .R0\n");
                storeR0(snd, sb);
                sb.append("BR $ILT").append(nLT).append("E\n");
                sb.append("ILT").append(nLT).append("T: MOVE #1, .R0\n");
                storeR0(snd, sb);
                sb.append("ILT").append(nLT).append("E: NOP");
                break;

            case "GE":
                int nGE = tmpLbl++;
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("CMP .R0, .R1\n");
                sb.append("BN $IGE").append(nGE).append("F\n");
                sb.append("MOVE #1, .R0\n");
                storeR0(snd, sb);
                sb.append("BR $IGE").append(nGE).append("E\n");
                sb.append("IGE").append(nGE).append("F: MOVE #0, .R0\n");
                storeR0(snd, sb);
                sb.append("IGE").append(nGE).append("E: NOP");
                break;

            case "LE":
                int nLE = tmpLbl++;
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("CMP .R0, .R1\n");
                sb.append("BN $ILE").append(nLE).append("T\n");
                sb.append("BZ $ILE").append(nLE).append("T\n");
                sb.append("MOVE #0, .R0\n");
                storeR0(snd, sb);
                sb.append("BR $ILE").append(nLE).append("E\n");
                sb.append("ILE").append(nLE).append("T: MOVE #1, .R0\n");
                storeR0(snd, sb);
                sb.append("ILE").append(nLE).append("E: NOP");
                break;

            case "EQ":
                int nEQ = tmpLbl++;
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("CMP .R0, .R1\n");
                sb.append("BZ $IEQ").append(nEQ).append("T\n");
                sb.append("MOVE #0, .R0\n");
                storeR0(snd, sb);
                sb.append("BR $IEQ").append(nEQ).append("E\n");
                sb.append("IEQ").append(nEQ).append("T: MOVE #1, .R0\n");
                storeR0(snd, sb);
                sb.append("IEQ").append(nEQ).append("E: NOP");
                break;

            case "NE":
                int nNE = tmpLbl++;
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("CMP .R0, .R1\n");
                sb.append("BNZ $INE").append(nNE).append("T\n");
                sb.append("MOVE #0, .R0\n");
                storeR0(snd, sb);
                sb.append("BR $INE").append(nNE).append("E\n");
                sb.append("INE").append(nNE).append("T: MOVE #1, .R0\n");
                storeR0(snd, sb);
                sb.append("INE").append(nNE).append("E: NOP");
                break;

            case "AND":
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("AND .R0, .R1\nMOVE .A, .R0\n");
                storeR0(snd, sb);
                break;

            case "OR":
                loadR0(res, sb);
                loadR1(fst, sb);
                sb.append("OR .R0, .R1\nMOVE .A, .R0\n");
                storeR0(snd, sb);
                break;

            case "NOT":
                int nNOT = tmpLbl++;
                loadR0(res, sb);
                sb.append("CMP .R0, #0\n");
                sb.append("BNZ $INOT").append(nNOT).append("F\n");
                sb.append("MOVE #1, .R0\n");
                storeR0(snd, sb);
                sb.append("BR $INOT").append(nNOT).append("E\n");
                sb.append("INOT").append(nNOT).append("F: MOVE #0, .R0\n");
                storeR0(snd, sb);
                sb.append("INOT").append(nNOT).append("E: NOP");
                break;

            case "NEG":
                loadR0(res, sb);
                sb.append("NEG .R0\n");
                storeR0(snd, sb);
                break;

            case "IFF":
                loadR0(res, sb);
                sb.append("CMP .R0, #0\n");
                sb.append("BZ $").append(((LabelIF) fst).getName());
                break;

            case "GOTO":
                sb.append("BR $").append(((LabelIF) res).getName());
                break;

            case "WRSTR":
                sb.append(buildWrStr(res.toString()));
                break;

            case "WRINT":
                if (res instanceof ValueIF) {
                    sb.append("WRINT #").append(((ValueIF) res).getValue()).append("\n");
                } else {
                    loadR0(res, sb);
                    sb.append("WRINT .R0\n");
                }
                sb.append("MOVE #10, .R0\nWRCHAR .R0");
                break;

            case "WRITB":
                int nWR = tmpLbl++;
                loadR0(res, sb);
                sb.append("CMP .R0, #0\n");
                sb.append("BNZ $IBT").append(nWR).append("\n");
                sb.append(buildWrStr("false")).append("\n");
                sb.append("BR $IBE").append(nWR).append("\n");
                sb.append("IBT").append(nWR).append(": NOP\n");
                sb.append(buildWrStr("true")).append("\n");
                sb.append("IBE").append(nWR).append(": NOP");
                break;

            case "GETFIELD":
                String fieldName = fst.toString();
                resolveAddressToR2(res, sb);
                int offset = getFieldOffset(res, fieldName);
                sb.append("MOVE #").append(offset).append(", .R3\n");
                sb.append("ADD .R2, .R3\nMOVE .A, .R2\n");
                sb.append("MOVE /.R2, .R0\n");
                storeR0(snd, sb);
                break;

            default:
                sb.append("; unhandled: ").append(op);
                break;
        }
        return sb.toString();
    }

    private boolean isFuncLabel(String name) {
        return name.startsWith("L_") && name.length() > 2 && !Character.isDigit(name.charAt(2));
    }

    private void loadR0(OperandIF op, StringBuilder sb) {
        if (op instanceof ValueIF) {
            Object v = ((ValueIF) op).getValue();
            int val = (v instanceof Boolean) ? (((Boolean) v) ? 1 : 0) : (Integer) v;
            sb.append("MOVE #").append(val).append(", .R0\n");
        } else {
            resolveAddressToR2(op, sb);
            sb.append("MOVE /.R2, .R0\n");
        }
    }

    private void loadR1(OperandIF op, StringBuilder sb) {
        if (op instanceof ValueIF) {
            Object v = ((ValueIF) op).getValue();
            int val = (v instanceof Boolean) ? (((Boolean) v) ? 1 : 0) : (Integer) v;
            sb.append("MOVE #").append(val).append(", .R1\n");
        } else {
            resolveAddressToR2(op, sb);
            sb.append("MOVE /.R2, .R1\n");
        }
    }

    private void storeR0(OperandIF dest, StringBuilder sb) {
        resolveAddressToR2(dest, sb);
        sb.append("MOVE .R0, /.R2\n");
    }

    private void resolveAddressToR2(OperandIF op, StringBuilder sb) {
        ScopeIF scope = null;
        String name = null;
        
        if (op instanceof VariableIF) { 
            scope = ((VariableIF) op).getScope(); 
            name = ((VariableIF) op).getName(); 
        } else if (op instanceof TemporalIF) { 
            scope = ((TemporalIF) op).getScope(); 
            name = ((TemporalIF) op).getName(); 
        }

        if (scope == null) return;

        // Si es el ámbito global o estamos fuera de una función, memoria estática
        if (scope.getId() == globalScopeId || !inFuncBody) { 
            String key = scope.getId() + "_" + name;
            int addr = globalAddrs.computeIfAbsent(key, k -> globalNextAddr++);
            sb.append("MOVE #").append(addr).append(", .R2\n");
        } else {
            // Resolver variables locales o parámetros contra .IX
            boolean isParam = false;
            int idx = 0, totalParams = 0;
            for (es.uned.lsi.compiler.semantic.symbol.SymbolIF s : scope.getSymbolTable().getSymbols()) {
                if (s.getClass().getSimpleName().equals("SymbolParameter")) {
                    if (s.getName().equals(name)) { isParam = true; idx = totalParams; }
                    totalParams++;
                }
            }
            if (isParam) {
                // Parámetros: Desplazamiento positivo sobre .IX
                int offset = 1 + (totalParams - idx);
                sb.append("MOVE .IX, .R2\nMOVE #").append(offset).append(", .R3\n");
                sb.append("ADD .R2, .R3\nMOVE .A, .R2\n");
            } else {
                // Locales/Temporales: Desplazamiento negativo sobre .IX
                String key = scope.getId() + "_" + name;
                int offset = localOffsets.computeIfAbsent(key, k -> currentLocalOffset++);
                sb.append("MOVE .IX, .R2\nMOVE #").append(offset).append(", .R3\n");
                sb.append("SUB .R2, .R3\nMOVE .A, .R2\n");
            }
        }
    }

    private String buildWrStr(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            sb.append("MOVE #").append((int) s.charAt(i)).append(", .R0\nWRCHAR .R0\n");
        }
        sb.append("MOVE #10, .R0\nWRCHAR .R0");
        return sb.toString();
    }

    private int getFieldOffset(OperandIF recOp, String fieldName) {
        if (recOp instanceof VariableIF) {
            VariableIF v = (VariableIF) recOp;
            es.uned.lsi.compiler.semantic.symbol.SymbolIF sym = v.getScope().getSymbolTable().getSymbol(v.getName());
            if (sym != null && sym.getType() instanceof compiler.semantic.type.TypeRecord) {
                compiler.semantic.type.TypeRecord rec = (compiler.semantic.type.TypeRecord) sym.getType();
                int idx = 0;
                for (String fname : rec.getFields().keySet()) {
                    if (fname.equalsIgnoreCase(fieldName)) return idx;
                    idx++;
                }
            }
        }
        return 0;
    }
}