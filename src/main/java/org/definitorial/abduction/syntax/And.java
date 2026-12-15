package org.definitorial.abduction.syntax;

import java.util.List;

public class And extends Formula {

	public And() {
		super();
	}

	public And(List<Formula> list) {
		super(list.size());
		this.setSubFormulas(list);
	}
	public And(Formula...args){
		super(args.length);
		for (int i=0;i<args.length;i++){
			this.getSubFormulas().add(args[i]);
		}
	}

    @Override
    public String toString() {
        return getSubFormulas().stream().map(Object::toString)
                .collect(java.util.stream.Collectors.joining(" ⊓ ", "(", ")"));
    }
}
