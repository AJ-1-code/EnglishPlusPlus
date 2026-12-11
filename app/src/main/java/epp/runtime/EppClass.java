package epp.runtime;

import java.util.Map;

import epp.ast.Stmt;

// An "essay about ..." definition, ready to be instantiated.
public record EppClass(
        String name,
        Stmt.Block header,
        Map<String, Stmt.MethodDef> methods,
        Stmt.Block closing,
        Environment definedIn,
        Module module) {}
