package org.definitorial.abduction.syntax;

public class AtomicRole extends RoleExpression implements Comparable<AtomicRole> {

	public AtomicRole() {
		super();
	}

	public AtomicRole(String str) {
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
	public int compareTo(AtomicRole atomicRole) {
		int i = this.getText().compareTo(atomicRole.getText());
		return i;
	}

}
