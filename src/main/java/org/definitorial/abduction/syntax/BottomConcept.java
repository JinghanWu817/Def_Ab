package org.definitorial.abduction.syntax;

public class BottomConcept extends ConceptExpression {

	private static final BottomConcept BC = new BottomConcept();

	private BottomConcept() {
		super("\u22A5");
	}

	public static BottomConcept getInstance() {
		return BC;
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
