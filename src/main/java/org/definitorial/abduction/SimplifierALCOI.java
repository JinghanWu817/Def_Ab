package org.definitorial.abduction;

import com.google.common.collect.Lists;
import org.definitorial.abduction.syntax.BottomConcept;
import org.definitorial.abduction.syntax.TopConcept;
import org.definitorial.abduction.syntax.*;
import org.definitorial.abduction.syntax.Formula;

import java.util.*;

public class SimplifierALCOI {
    public Formula getSimplifiedForm(Formula formula) throws CloneNotSupportedException {

        Formula next = simplifiedForm(formula);
        while (!formula.equals(next)) {
            formula = next;
            next = simplifiedForm(formula);
        }
        return next;
    }

    private Formula simplifiedForm(final Formula input) throws CloneNotSupportedException {

        Formula formula = input.clone();

        formula = getNNF(formula);
        formula = flatten(formula);
        formula = deduplicate(formula);
        formula = simplifyConstants(formula);

        return formula;
    }

    private Formula flatten(Formula formula) {

        if (formula instanceof Negation) {
            formula.getSubFormulas().set(0, flatten(formula.getSubFormulas().get(0)));
            return formula;

        } else if (formula instanceof Exists) {
            if (formula.getSubFormulas().get(1) == BottomConcept.getInstance()) {
                return BottomConcept.getInstance();

            } else {
                formula.getSubFormulas().set(1, flatten(formula.getSubFormulas().get(1)));
                return formula;
            }

        } else if (formula instanceof Forall) {
            if (formula.getSubFormulas().get(1) == TopConcept.getInstance()) {
                return TopConcept.getInstance();

            } else if (formula.getSubFormulas().get(1) instanceof And) {
                List<Formula> filler_conjunct_list = formula.getSubFormulas().get(1).getSubFormulas();
                List<Formula> new_conjunct_list = new ArrayList<>();
                for (Formula filler_conjunct : filler_conjunct_list) {
                    new_conjunct_list.add(new Forall(formula.getSubFormulas().get(0), flatten(filler_conjunct)));
                }
                return new And(new_conjunct_list);

            } else {
                formula.getSubFormulas().set(1, flatten(formula.getSubFormulas().get(1)));
                return formula;
            }

        } else if (formula instanceof And) {

            if (formula.getSubFormulas().size() == 1) {
                return flatten(formula.getSubFormulas().get(0));

            } else if (formula.getSubFormulas().stream().anyMatch(And.class::isInstance)) {
                List<Formula> conjunct_list = formula.getSubFormulas();
                List<Formula> new_conjunct_list = new ArrayList<>();

                for (Formula conjunct : conjunct_list) {
                    if (conjunct instanceof And) {
                        new_conjunct_list.addAll(conjunct.getSubFormulas());
                    } else {
                        new_conjunct_list.add(conjunct);
                    }
                }
                formula.getSubFormulas().clear();
                formula.getSubFormulas().addAll(new_conjunct_list);
                return flatten(formula);

            } else {
                for (int i = 0; i < formula.getSubFormulas().size(); i++) {
                    formula.getSubFormulas().set(i, flatten(formula.getSubFormulas().get(i)));
                }
                return formula;
            }

        } else if (formula instanceof Or) {

            if (formula.getSubFormulas().size() == 1) {
                return flatten(formula.getSubFormulas().get(0));

            } else if (formula.getSubFormulas().stream().anyMatch(Or.class::isInstance)) {
                List<Formula> disjunct_list = formula.getSubFormulas();
                List<Formula> new_disjunct_list = new ArrayList<>();

                for (Formula disjunct : disjunct_list) {
                    if (disjunct instanceof Or) {
                        new_disjunct_list.addAll(disjunct.getSubFormulas());
                    } else {
                        new_disjunct_list.add(disjunct);
                    }
                }
                formula.getSubFormulas().clear();
                formula.getSubFormulas().addAll(new_disjunct_list);
                return flatten(formula);

            } else {
                for (int i = 0; i < formula.getSubFormulas().size(); i++) {
                    formula.getSubFormulas().set(i, flatten(formula.getSubFormulas().get(i)));
                }
                return formula;
            }
        }

        return formula;
    }

    private Formula deduplicate(Formula formula) {

        if (formula instanceof Negation) {
            formula.getSubFormulas().set(0, deduplicate(formula.getSubFormulas().get(0)));
            return formula;

        } else if (formula instanceof Exists) {
            formula.getSubFormulas().set(1, deduplicate(formula.getSubFormulas().get(1)));
            return formula;

        } else if (formula instanceof Or) {
            List<Formula> operand_list = formula.getSubFormulas();
            List<Formula> new_operand_list = new ArrayList<>();
            for (Formula operand : operand_list) {
                Formula new_operand = deduplicate(operand);
                if (!new_operand_list.contains(new_operand)) {
                    new_operand_list.add(new_operand);
                }
            }
            if (new_operand_list.size() == 1) {
                return new_operand_list.get(0);
            } else {
                formula.getSubFormulas().clear();
                formula.getSubFormulas().addAll(new_operand_list);
                return formula;
            }
        }

        return formula;
    }

    private Formula simplifyConstants(Formula formula) {

        if (formula instanceof Negation) {
            formula.getSubFormulas().set(0, simplifyConstants(formula.getSubFormulas().get(0)));
            return formula;

        } else if (formula instanceof Exists || formula instanceof Forall) {
            formula.getSubFormulas().set(1, simplifyConstants(formula.getSubFormulas().get(1)));
            return formula;

        } else if (formula instanceof And) {
            List<Formula> conjunct_list = formula.getSubFormulas();
            List<Formula> new_conjunct_list = new ArrayList<>();

            for (int i = 0; i < conjunct_list.size(); i++) {
                if (conjunct_list.get(i) == BottomConcept.getInstance()) {
                    return BottomConcept.getInstance();
                }
                for (int j = i + 1; j < conjunct_list.size(); j++) {
                    if (conjunct_list.get(j).negationComplement(conjunct_list.get(i))) {
                        return BottomConcept.getInstance();
                    }
                }
                if (conjunct_list.get(i) != TopConcept.getInstance()) {
                    new_conjunct_list.add(simplifyConstants(conjunct_list.get(i)));
                }
            }

            if (new_conjunct_list.isEmpty()) {
                return TopConcept.getInstance();

            } else if (new_conjunct_list.size() == 1) {
                return new_conjunct_list.get(0);

            } else {
                formula.getSubFormulas().clear();
                formula.getSubFormulas().addAll(new_conjunct_list);
                return formula;
            }

        } else if (formula instanceof Or) {
            List<Formula> disjunct_list = formula.getSubFormulas();
            List<Formula> new_disjunct_list = new ArrayList<>();

            for (int i = 0; i < disjunct_list.size(); i++) {
                if (disjunct_list.get(i) == TopConcept.getInstance()) {
                    return TopConcept.getInstance();
                }
                for (int j = i + 1; j < disjunct_list.size(); j++) {
                    if (disjunct_list.get(j).negationComplement(disjunct_list.get(i))) {
                        return TopConcept.getInstance();
                    }
                }
                if (disjunct_list.get(i) != BottomConcept.getInstance()) {
                    new_disjunct_list.add(simplifyConstants(disjunct_list.get(i)));
                }
            }

            if (new_disjunct_list.isEmpty()) {
                return BottomConcept.getInstance();

            } else if (new_disjunct_list.size() == 1) {
                return new_disjunct_list.get(0);

            } else {
                formula.getSubFormulas().clear();
                formula.getSubFormulas().addAll(new_disjunct_list);
                return formula;
            }
        }

        return formula;
    }
    private Formula getNNF(Formula formula) {

        if (formula instanceof Negation) {
            Formula operand = formula.getSubFormulas().get(0);

            if (operand == TopConcept.getInstance()) {
                return BottomConcept.getInstance();

            } else if (operand == BottomConcept.getInstance()) {
                return TopConcept.getInstance();

            } else if (operand instanceof Negation) {
                return getNNF(operand.getSubFormulas().get(0));

            } else if (operand instanceof Exists) {
                return new Forall(getNNF(operand.getSubFormulas().get(0)),
                        getNNF(new Negation(operand.getSubFormulas().get(1))));

            } else if (operand instanceof Forall) {
                return new Exists(getNNF(operand.getSubFormulas().get(0)),
                        getNNF(new Negation(operand.getSubFormulas().get(1))));

            } else if (operand instanceof And) {
                List<Formula> conjunct_list = operand.getSubFormulas();
                List<Formula> new_conjunct_list = new ArrayList<>();
                for (Formula conjunct : conjunct_list) {
                    new_conjunct_list.add(getNNF(new Negation(conjunct)));
                }
                return new Or(new_conjunct_list);

            } else if (operand instanceof Or) {
                List<Formula> disjunct_list = operand.getSubFormulas();
                List<Formula> new_disjunct_list = new ArrayList<>();
                for (Formula disjunct : disjunct_list) {
                    new_disjunct_list.add(getNNF(new Negation(disjunct)));
                }
                return new And(new_disjunct_list);

            }
            else {
                return formula;
            }

        } else if (formula instanceof Exists || formula instanceof Forall) {
            formula.getSubFormulas().set(0, getNNF(formula.getSubFormulas().get(0)));
            formula.getSubFormulas().set(1, getNNF(formula.getSubFormulas().get(1)));
            return formula;

        } else if (formula instanceof And || formula instanceof Or) {
            for (int i = 0; i < formula.getSubFormulas().size(); i++) {
                formula.getSubFormulas().set(i, getNNF(formula.getSubFormulas().get(i)));
            }
            return formula;
        }

        return formula;
    }

    public List<Formula> getCNF(Formula formula) {
        return splitDisjunction(formula, false);
    }

    public List<Formula> splitDisjunction(Formula formula, boolean allowFactored) {
        if (!(formula instanceof Or) || formula.getSubFormulas().stream().noneMatch(And.class::isInstance))
            return Collections.singletonList(formula);
        var terms = new ArrayList<List<Formula>>();
        for (Formula disjunct : formula.getSubFormulas()) {
            terms.add(disjunct instanceof And
                    ? new ArrayList<>(new LinkedHashSet<>(disjunct.getSubFormulas())) : List.of(disjunct));
        }
        var clauses = new ArrayList<Formula>();
        distribute(terms, clauses, allowFactored);
        return clauses;
    }

    // E ∨ (A ∧ G1) ∨ ... ∨ (A ∧ Gn) = (E ∨ A) ∧ (E ∨ G1 ∨ ... ∨ Gn).
    // Factor before taking products, including when only a subset of terms shares A.
    private void distribute(List<List<Formula>> terms, List<Formula> clauses, boolean allowFactored) {
        var frequency = new LinkedHashMap<Formula, Integer>();
        for (var term : terms) {
            if (term.isEmpty()) return; // the empty conjunction makes the disjunction true
            for (var part : term) frequency.merge(part, 1, Integer::sum);
        }
        var shared = frequency.entrySet().stream().filter(e -> e.getValue() > 1)
                .max(Map.Entry.comparingByValue());
        // H is an OWL concept expression. Only background reduction needs flat CNF.
        // Keep independent conjunctions together instead of multiplying their sizes.
        if (allowFactored) {
            var conjunctions = terms.stream().filter(t -> t.size() > 1).toList();
            if (conjunctions.size() > 1 && (shared.isEmpty()
                    || !conjunctions.stream().allMatch(t -> t.contains(shared.get().getKey())))) {
                clauses.add(new Or(terms.stream()
                        .map(t -> t.size() == 1 ? t.get(0) : new And(t)).toList()));
                return;
            }
        }
        if (shared.isPresent()) {
            Formula factor = shared.get().getKey();
            var outside = new ArrayList<List<Formula>>();
            var residual = new ArrayList<List<Formula>>();
            for (var term : terms) {
                if (term.contains(factor)) {
                    var rest = new ArrayList<>(term);
                    rest.remove(factor);
                    residual.add(rest);
                } else {
                    outside.add(term);
                }
            }
            residual.addAll(outside);
            outside.add(List.of(factor));
            distribute(outside, clauses, allowFactored);
            distribute(residual, clauses, allowFactored);
            return;
        }
        for (var clause : Lists.cartesianProduct(terms))
            clauses.add(clause.size() == 1 ? clause.get(0) : new Or(clause));
    }

    public List<Formula> getClauses(List<Formula> input_list) {

        List<Formula> output_list = new ArrayList<>();

        for (Formula axiom : input_list) {
            output_list.add(getClause(axiom));
        }
        return output_list;
    }

    private Formula getClause(Formula formula) {

        if (formula instanceof Inclusion) {
            List<Formula> disjunct_list = new ArrayList<>();

            Formula subsumee = formula.getSubFormulas().get(0);
            Formula subsumer = formula.getSubFormulas().get(1);

            if (subsumee instanceof Negation) {
                disjunct_list.add(subsumee.getSubFormulas().get(0));
            } else {
                disjunct_list.add(new Negation(subsumee));
            }

            disjunct_list.add(subsumer);

            return new Or(disjunct_list);

        }

        return formula;
    }

}
