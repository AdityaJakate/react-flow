package com.eqomply.rbisimplify.howitworks;

import java.util.List;

/**
 * A parser or rule component as the admin's How it works page describes it: what it does and what it can't do. Each
 * one is written next to the code it describes (usually as a small {@link PartDescription} bean nested in the class),
 * so a change to the rules and a change to their description sit in the same file.
 */
public interface HowItWorksPart {
    /** Stable id, for example due-rule-parser. */
    String id();

    String name();

    /** Which step or screen uses it, in plain words. */
    String usedBy();

    /** What it does, one plain sentence each. */
    List<String> rules();

    /** What it can't do or may get wrong, one plain sentence each. */
    List<String> limits();
}
