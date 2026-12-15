package org.definitorial.abduction;

import org.definitorial.abduction.syntax.Formula;

public class CyclicCaseException extends Exception {
    public CyclicCaseException(Formula formula) {
        super("Cyclic pivot in clause " + formula);
    }
}
