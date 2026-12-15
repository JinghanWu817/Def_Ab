package org.definitorial.abduction.syntax;

public class InverseRole extends RoleExpression implements Comparable<InverseRole> {

    public InverseRole() {
        super();
    }

    public InverseRole(String str) {
        super();
        setText(str + "⁻");
    }

    public InverseRole(Formula role) {
        super();
        setText(role instanceof InverseRole inverse ? inverse.namedRoleText() : role.getText() + "⁻");
    }

    public static RoleExpression inverseOf(Formula role) {
        if (role instanceof InverseRole inverse) return new AtomicRole(inverse.namedRoleText());
        return new InverseRole(role);
    }

    public String namedRoleText() {
        String text = getText();
        return text.endsWith("⁻") ? text.substring(0, text.length() - 1) : text;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof InverseRole inverse && java.util.Objects.equals(getText(), inverse.getText());
    }

    @Override
    public String toString() {
        return this.getText();
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hashCode(getText());
    }

    @Override
    public int compareTo(InverseRole inverseRole) {
        return this.getText().compareTo(inverseRole.getText());
    }
}
