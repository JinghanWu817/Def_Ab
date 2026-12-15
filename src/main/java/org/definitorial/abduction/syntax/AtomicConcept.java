package org.definitorial.abduction.syntax;

public class AtomicConcept extends ConceptExpression implements Comparable<AtomicConcept> {

	public AtomicConcept() {
		super();
	}

	public AtomicConcept(String str) {
		super(str);
	}

	@Override
	public String toString() {
		return this.getText();
	}

	@Override
	public int hashCode() {
		return getText().hashCode();
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) return true;
		if (obj == null || getClass() != obj.getClass()) return false;
		AtomicConcept that = (AtomicConcept) obj;
		return this.getText().equals(that.getText());
	}

	@Override
	public int compareTo(AtomicConcept concept) {
		int i = this.getText().compareTo(concept.getText());
		return i;
	}
}
