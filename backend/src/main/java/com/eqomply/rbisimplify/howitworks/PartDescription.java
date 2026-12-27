package com.eqomply.rbisimplify.howitworks;

import java.util.List;

/** A fixed {@link HowItWorksPart}: the base of the description beans that parser classes hold. */
public abstract class PartDescription implements HowItWorksPart {
    private final String id;
    private final String name;
    private final String usedBy;
    private final List<String> rules;
    private final List<String> limits;

    protected PartDescription(String id, String name, String usedBy, List<String> rules, List<String> limits) {
        this.id = id; this.name = name; this.usedBy = usedBy; this.rules = List.copyOf(rules); this.limits = List.copyOf(limits);
    }

    @Override public final String id() { return id; }
    @Override public final String name() { return name; }
    @Override public final String usedBy() { return usedBy; }
    @Override public final List<String> rules() { return rules; }
    @Override public final List<String> limits() { return limits; }
}
