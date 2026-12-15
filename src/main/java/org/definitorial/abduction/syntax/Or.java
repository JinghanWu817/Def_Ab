package org.definitorial.abduction.syntax;

import java.util.List;

public class Or extends Formula {

	public Or() {
		super();
		this.getSubFormulas().clear();
	}

	public Or(List<Formula> list) {
		super(list.size());
		this.setSubFormulas(list);
	}

	public Or(Formula...args){
		super(args.length);
		for (int i=0;i<args.length;i++){
			this.getSubFormulas().add(args[i]);
		}
	}

    @Override
    public String toString() {
        return getSubFormulas().stream().map(Object::toString)
                .collect(java.util.stream.Collectors.joining(" ⊔ ", "(", ")"));
    }
}
