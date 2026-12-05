# Compilador para un lenguaje tipo Ada

Compilador completo para un lenguaje imperativo de estilo Ada, desarrollado en **Java** como práctica de *Procesadores del Lenguaje II* (Grado en Ingeniería Informática, curso 2025-2026).

Traduce programas fuente a **código ensamblador de la máquina virtual ENS2001**, cubriendo todas las fases de un compilador:

- **Análisis léxico**: especificación en JFlex (`doc/specs/scanner.flex`).
- **Análisis sintáctico**: gramática LALR en CUP (`doc/specs/parser.cup`).
- **Análisis semántico**: tabla de símbolos, sistema de tipos (simples, registros, vectores, punteros…) y comprobación de ámbitos.
- **Código intermedio**: generación de cuartetos con temporales y etiquetas.
- **Código final**: traducción a ensamblador ENS2001, con gestión de registros de activación, paso de parámetros y llamadas a subprogramas.

## Estructura

| Ruta | Contenido |
|------|-----------|
| `doc/specs/` | Especificaciones léxica (`scanner.flex`) y sintáctica (`parser.cup`) |
| `src/compiler/` | Código Java del compilador (léxico, sintaxis, semántica, código intermedio y final) |
| `doc/test/` | Programas de prueba (`.hu`) y salida esperada |
| `doc/config/build.xml` | Script de Ant para generar, compilar y probar |
| `lib/` | JFlex, CUP y librerías de soporte de la asignatura |

## Uso

Requiere **Java** y **Apache Ant**.

```bash
cd doc/config
ant build            # genera scanner y parser, y compila
ant finalTest        # compila el programa de prueba configurado
ant completeTest     # ejecuta toda la batería de pruebas
```

## Notas

El proyecto parte de la arquitectura base que facilita el equipo docente de la asignatura (UNED). El trabajo propio está en las especificaciones JFlex/CUP, las acciones semánticas, la tabla de símbolos, los tipos y la generación de código intermedio y final.

**Tecnologías:** Java · JFlex · CUP · Ant · ENS2001
