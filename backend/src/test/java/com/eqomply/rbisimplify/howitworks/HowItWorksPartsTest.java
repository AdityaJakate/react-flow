package com.eqomply.rbisimplify.howitworks;

import com.eqomply.rbisimplify.ai.AiCheckService;
import com.eqomply.rbisimplify.ai.AiRunLog;
import com.eqomply.rbisimplify.ai.ChapterReading;
import com.eqomply.rbisimplify.entitytype.EntityClassAliases;
import com.eqomply.rbisimplify.obligation.BearerRules;
import com.eqomply.rbisimplify.obligation.DutySentenceScanner;
import com.eqomply.rbisimplify.obligation.InForceDates;
import com.eqomply.rbisimplify.obligation.DutyRisk;
import com.eqomply.rbisimplify.obligation.RejectionMemory;
import com.eqomply.rbisimplify.review.AuditSampler;
import com.eqomply.rbisimplify.review.BatchRules;
import com.eqomply.rbisimplify.review.ContactMask;
import com.eqomply.rbisimplify.review.SecondCheckPolicy;
import com.eqomply.rbisimplify.ai.ShadowCandidates;
import com.eqomply.rbisimplify.applicability.JsonRuleEngine;
import com.eqomply.rbisimplify.golden.GoldenScorer;
import com.eqomply.rbisimplify.crosswalk.RepealAnnexParser;
import com.eqomply.rbisimplify.crosswalk.WithdrawnListParser;
import com.eqomply.rbisimplify.document.ProfileParser;
import com.eqomply.rbisimplify.faq.FaqIndexParser;
import com.eqomply.rbisimplify.faq.FaqLinker;
import com.eqomply.rbisimplify.faq.FaqPageParser;
import com.eqomply.rbisimplify.ingest.rbi.RbiPageParser;
import com.eqomply.rbisimplify.ingest.rbi.RbiTextFacts;
import com.eqomply.rbisimplify.match.DocumentMatcher;
import com.eqomply.rbisimplify.obligation.DueRuleParser;
import com.eqomply.rbisimplify.obligation.DutyClassifier;
import com.eqomply.rbisimplify.obligation.ObligationMatcher;
import com.eqomply.rbisimplify.obligation.QuoteVerifier;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.export.ExportGate;
import com.eqomply.rbisimplify.obligation.SentencePicker;
import com.eqomply.rbisimplify.obligation.FactCheck;
import com.eqomply.rbisimplify.obligation.MeaningWords;
import com.eqomply.rbisimplify.returns.ReturnMentions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every parser and rule class the How it works page lists describes itself next to its code, as a Spring bean the
 * page collects. Adding a parser here that has no description, or deleting one's description, fails this test.
 */
class HowItWorksPartsTest {
    static final List<Class<?>> DESCRIBED = List.of(RbiPageParser.class, RbiTextFacts.class, WithdrawnListParser.class,
            FaqIndexParser.class, FaqPageParser.class, FaqLinker.class, ObligationMatcher.class, AiRunLog.class, ShadowCandidates.class, ParagraphIndex.class, QuoteVerifier.class,
            SentencePicker.class, FactCheck.class, MeaningWords.class,
            DueRuleParser.class, DutyClassifier.class, RepealAnnexParser.class, ReturnMentions.class, JsonRuleEngine.class,
            DocumentMatcher.class, ProfileParser.class, ExportGate.class, GoldenScorer.class, RejectionMemory.class, DutyRisk.class,
            SecondCheckPolicy.class, AuditSampler.class, BatchRules.class, ContactMask.class, AiCheckService.class,
            ChapterReading.class, BearerRules.class, InForceDates.class, DutySentenceScanner.class, EntityClassAliases.class,
            com.eqomply.rbisimplify.amendment.AmendmentGrammar.class, com.eqomply.rbisimplify.amendment.AmendmentApplier.class,
            com.eqomply.rbisimplify.review.DutyTextFollowUp.class, com.eqomply.rbisimplify.successor.SuccessorRules.class,
            com.eqomply.rbisimplify.document.VersionTimeline.class, com.eqomply.rbisimplify.obligation.ClauseSpans.class,
            com.eqomply.rbisimplify.ingest.rbi.AnnexText.class, com.eqomply.rbisimplify.definition.DefinitionParser.class,
            com.eqomply.rbisimplify.carveout.CarveOutRules.class);

    static List<Class<?>> described() { return DESCRIBED; }

    /** The one nested class of {@code owner} that is a {@link HowItWorksPart}. */
    static Class<?> descriptionOf(Class<?> owner) {
        List<Class<?>> found = Arrays.stream(owner.getDeclaredClasses()).filter(HowItWorksPart.class::isAssignableFrom).toList();
        assertEquals(1, found.size(), owner.getSimpleName() + " should hold exactly one description of itself");
        return found.get(0);
    }

    static HowItWorksPart part(Class<?> owner) throws Exception {
        return (HowItWorksPart) descriptionOf(owner).getDeclaredConstructor().newInstance();
    }

    @ParameterizedTest
    @MethodSource("described")
    void describesItselfAsABean(Class<?> owner) throws Exception {
        Class<?> d = descriptionOf(owner);
        assertTrue(d.isAnnotationPresent(Component.class), "a bean, so the page finds it");
        assertTrue(d.isAnnotationPresent(Order.class), "an order, so the page lists it in the flow's order");
        HowItWorksPart p = part(owner);
        assertFalse(p.id().isBlank());
        assertFalse(p.name().isBlank());
        assertFalse(p.usedBy().isBlank());
        assertFalse(p.rules().isEmpty(), "rules");
        assertFalse(p.limits().isEmpty(), "limits");
        for (String line : concat(p.rules(), p.limits())) {
            assertFalse(line.isBlank());
            assertFalse(line.contains("—"), "plain words, no em dashes: " + line);
        }
    }

    @Test
    void idsAndOrdersAreUnique() throws Exception {
        Set<String> ids = new HashSet<>();
        Set<Integer> orders = new HashSet<>();
        for (Class<?> owner : DESCRIBED) {
            assertTrue(ids.add(part(owner).id()), "id used twice: " + part(owner).id());
            assertTrue(orders.add(descriptionOf(owner).getAnnotation(Order.class).value()), "order used twice in " + owner.getSimpleName());
        }
    }

    private static List<String> concat(List<String> a, List<String> b) {
        return Stream.concat(a.stream(), b.stream()).toList();
    }
}
