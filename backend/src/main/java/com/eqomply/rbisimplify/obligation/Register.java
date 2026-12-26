package com.eqomply.rbisimplify.obligation;

/** Which obligations count in the default register. Pure. */
public final class Register {
    private Register() {}

    /**
     * Live documents only, not retired, and not a bare "these rules take effect" line, which is shown as an event.
     */
    public static boolean counts(Obligation o, boolean documentLive) {
        return documentLive && !o.retired() && o.dueKind != DueKind.TAKES_EFFECT;
    }

    public static boolean takesEffectEvent(Obligation o, boolean documentLive) {
        return documentLive && !o.retired() && o.dueKind == DueKind.TAKES_EFFECT;
    }
}
