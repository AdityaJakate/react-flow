package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.match.ProfileQuestions;

import java.util.Locale;
import java.util.Map;

/** Whose register an export holds: the reader's own (their answers) or every entity type's. */
public enum ExportScope {
    MINE, ALL;

    /**
     * "mine" or "all"; absent means mine when the answers name an entity type, else all.
     *
     * @throws IllegalArgumentException for another value, or mine without an entity type (a 400)
     */
    public static ExportScope resolve(String scope, Map<String, Object> profile) {
        boolean hasType = profile.get(ProfileQuestions.ENTITY_TYPE) != null;
        if (scope == null || scope.isBlank()) return hasType ? MINE : ALL;
        ExportScope s = switch (scope.strip().toLowerCase(Locale.ROOT)) {
            case "mine" -> MINE;
            case "all" -> ALL;
            default -> throw new IllegalArgumentException("scope must be mine or all.");
        };
        if (s == MINE && !hasType) throw new IllegalArgumentException("Choose your entity type first, or use scope=all.");
        return s;
    }
}
