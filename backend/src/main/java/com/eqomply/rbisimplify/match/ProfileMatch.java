package com.eqomply.rbisimplify.match;

import com.eqomply.rbisimplify.applicability.ApplicabilityEngine;
import com.eqomply.rbisimplify.document.Document;
import com.eqomply.rbisimplify.document.Dtos.MatchReason;
import com.eqomply.rbisimplify.document.Dtos.ProfileAnswer;
import com.eqomply.rbisimplify.entitytype.EntityClassAliases;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.*;

/**
 * One reader's answers, ready to match documents and to explain the result in the setup questions' words. A rule that
 * still names an older class (NBFC-D, NBFC-ND-SI) is read as today's type, NBFC type and layers ({@link EntityClassAliases}).
 */
public final class ProfileMatch {
    private final ApplicabilityEngine engine;
    private final Map<String, Object> profile;
    private final ProfileQuestions questions;
    private final Map<Long, List<JsonNode>> chapterRules;
    private final EntityClassAliases aliases;

    ProfileMatch(ApplicabilityEngine engine, Map<String, Object> profile, ProfileQuestions questions,
                 Map<Long, List<JsonNode>> chapterRules) {
        this(engine, profile, questions, chapterRules, EntityClassAliases.NONE);
    }

    ProfileMatch(ApplicabilityEngine engine, Map<String, Object> profile, ProfileQuestions questions,
                 Map<Long, List<JsonNode>> chapterRules, EntityClassAliases aliases) {
        this.engine = engine; this.profile = profile; this.questions = questions; this.chapterRules = chapterRules;
        this.aliases = aliases == null ? EntityClassAliases.NONE : aliases;
    }

    public boolean matches(JsonNode rule) {
        return engine.matches(aliases.normalize(rule), profile);
    }

    /**
     * Whether a document with this rule applies at all (applies or partly): its own rule alone decides, as in
     * {@link DocumentMatcher}, so neither its chapters' nor its obligations' rules are needed.
     */
    public boolean applies(JsonNode documentRule) {
        return engine.matches(aliases.normalize(documentRule), profile);
    }

    /** @param obligationRules the rules of the document's current obligations */
    public DocumentMatch match(Document d, Collection<JsonNode> obligationRules) {
        return DocumentMatcher.match(engine, profile, aliases.normalize(d.applicability),
                chapterRules(d).stream().map(aliases::normalize).toList(),
                obligationRules.stream().map(aliases::normalize).toList());
    }

    public List<JsonNode> chapterRules(Document d) {
        return d.id == null ? List.of() : chapterRules.getOrDefault(d.id, List.of());
    }

    public List<MatchReason> reasons(DocumentMatch m) {
        return m.conditions().stream().map(sc -> new MatchReason(sc.condition().attr(), questions.question(sc.condition().attr()),
                questions.answer(sc.condition().attr(), profile.get(sc.condition().attr())), questions.ruleNeeds(sc.condition()),
                sc.condition().met(), sc.scope().apiValue())).toList();
    }

    /** The reader's answers to the attributes these rules read, in the order first read. */
    public List<ProfileAnswer> answersUsed(Collection<JsonNode> rules) {
        Set<String> attrs = new LinkedHashSet<>();
        for (JsonNode r : rules) attrs.addAll(engine.attributes(r));
        return attrs.stream().map(a -> new ProfileAnswer(a, questions.question(a), questions.answer(a, profile.get(a)))).toList();
    }
}
