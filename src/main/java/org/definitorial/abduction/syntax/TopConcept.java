package org.definitorial.abduction.syntax;

public class TopConcept extends ConceptExpression {

	private static final TopConcept TC = new TopConcept();

	private TopConcept() {
		super("\u22A4");
	}

	public static TopConcept getInstance() {
		return TC;
	}

	@Override
	public String toString() {
		return this.getText();
	}

	@Override
	public int hashCode() {
		return getClass().hashCode();
	}
}
