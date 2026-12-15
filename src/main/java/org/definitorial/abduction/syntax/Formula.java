package org.definitorial.abduction.syntax;

import java.util.ArrayList;
import java.util.List;

public class Formula {

	private List<Formula> subformulas;
	private String text;

	// 构造函数，创建一个空的公式对象
	public Formula() {
		this.subformulas = new ArrayList<>();
	}

	// 构造函数。接受一个字符串参数，用于设置文本的公式表示
	public Formula(String str) {
		this();
		this.setText(str);
	}

	// 构造函数。接受一个表示子公式数量的参数，用于初始化子公式列表的容量
	public Formula(int arity) {
		this.subformulas = new ArrayList<>(arity);
	}

	// 获取公式的文本
	public String getText() {
		return this.text;
	}

	// 设置公式文本
	public void setText(String text) {
		this.text = text;
	}

	// 获取子公式列表
	public List<Formula> getSubFormulas() {
		return this.subformulas;
	}

	// 添加子公式
	public void setSubFormulas(Formula formula) {
		this.subformulas.add(formula);
	}

	// 添加子公式
	public void setSubFormulas(Formula formula1, Formula formula2) {
		this.subformulas.add(formula1);
		this.subformulas.add(formula2);
	}

	// 添加子公式
	public void setSubFormulas(List<Formula> list) {
		this.subformulas.addAll(list);
	}

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (other == null || getClass() != other.getClass()) return false;
        Formula f = (Formula) other;
        if (text != null) return text.equals(f.text);
        if (this instanceof And || this instanceof Or)
            return new java.util.HashSet<>(subformulas).equals(new java.util.HashSet<>(f.subformulas));
        return subformulas.equals(f.subformulas);
    }

	/**
	 * 判断两个公式是否为否定互补关系的方法，即一个公式是否是另一个公式的否定
	 * @param formula
	 * @return
	 */
	public boolean negationComplement(Formula formula) {
		return (this instanceof Negation && getSubFormulas().get(0).equals(formula))
                || (formula instanceof Negation && formula.getSubFormulas().get(0).equals(this));
	}

	/**
	 * 重写 clone 方法，用于克隆一个公式对象
	 * @return
	 * @throws CloneNotSupportedException
	 */
	@Override
	public Formula clone() throws CloneNotSupportedException {

		if (this == TopConcept.getInstance()) {
			return TopConcept.getInstance();

		} else if (this == BottomConcept.getInstance()) {
			return BottomConcept.getInstance();

		} else if (this instanceof AtomicConcept) {
			return new AtomicConcept(this.getText());

		} else if (this instanceof AtomicRole) {
			return new AtomicRole(this.getText());

		} else if (this instanceof Negation) {
			return new Negation(this.getSubFormulas().get(0).clone());

		} else if (this instanceof Exists) {
			return new Exists(this.getSubFormulas().get(0).clone(),
					this.getSubFormulas().get(1).clone());

		} else if (this instanceof Forall) {
			return new Forall(this.getSubFormulas().get(0).clone(),
					this.getSubFormulas().get(1).clone());

		} else if (this instanceof Inclusion) {
			return new Inclusion(this.getSubFormulas().get(0).clone(),
					this.getSubFormulas().get(1).clone());

		} else if (this instanceof And) {
			List<Formula> conjunct_list = this.getSubFormulas();
			List<Formula> new_conjunct_list = new ArrayList<>();
			for (Formula conjunct : conjunct_list) {
				new_conjunct_list.add(conjunct.clone());
			}
			return new And(new_conjunct_list);

		} else if (this instanceof Or) {
			List<Formula> disjunct_list = this.getSubFormulas();
			List<Formula> new_disjunct_list = new ArrayList<>();
			for (Formula disjunct : disjunct_list) {
				new_disjunct_list.add(disjunct.clone());
			}
			return new Or(new_disjunct_list);
		}
		return this;
	}

	@Override
	public int hashCode() {
		if (this instanceof And || this instanceof Or) {
            return new java.util.HashSet<>(getSubFormulas()).hashCode();
        }
        return getSubFormulas().hashCode();
	}

}
