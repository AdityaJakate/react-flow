package com.eqomply.rbisimplify.definition;

import com.eqomply.rbisimplify.definition.DefinitionParser.Definition;
import com.eqomply.rbisimplify.definition.DefinitionParser.Source;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** TEST DATA: every definition here was written for these tests in RBI's style; none is RBI's text. */
class DefinitionParserTest {
    static final String DEFINITIONS = "(1) In these Directions, unless the context otherwise requires, the terms herein shall bear the meanings assigned to them below:\n"
            + "(i) \"Board\" means the Board of Directors of the NBFC;\n"
            + "(ii) \u201cChief Compliance Officer\u201d or \u201cCCO\u201d shall mean the officer appointed under paragraph 6;\n"
            + "(iii) \"Regulated Entity\" includes every NBFC registered with the Reserve Bank;\n"
            + "(iv) \"large exposure\" (LE) means an exposure of ten per cent or more of Tier 1 capital.\n"
            + "(2) All other expressions shall have the meanings given in the RBI Act, 1934.";

    static Source para(String no, String chapter, String body) {
        return new Source(no, "c1", chapter, null, body, false);
    }

    @Test
    void quotedDefinitionsInClausesOfThePreliminaryChapter() {
        List<Definition> d = DefinitionParser.parse(List.of(para("3", "Chapter I: Preliminary", DEFINITIONS)));
        assertEquals(List.of("Board", "Chief Compliance Officer", "CCO", "Regulated Entity", "large exposure"), d.stream().map(Definition::term).toList());
        Definition board = d.get(0);
        assertEquals("(1)(i)", board.clause());
        assertEquals("(i) \"Board\" means the Board of Directors of the NBFC;", board.text());
        assertEquals(board.text(), DEFINITIONS.substring(board.start(), board.end()));
        assertEquals("(1)(ii)", d.get(2).clause(), "both names of one definition share its clause");
        assertEquals(d.get(1).text(), d.get(2).text());
    }

    @Test
    void shallMeanReferesToAndSentences() {
        String body = "\"Fraud\" shall mean a deliberate act of omission or commission. Credit exposure refers to the funded and non-funded limits. "
                + "This Direction refers to all NBFCs.";
        List<Definition> d = DefinitionParser.parse(List.of(new Source("2", "c1", null, "Definitions", body, false)));
        assertEquals(List.of("Fraud", "Credit exposure"), d.stream().map(Definition::term).toList(), "\"This Direction refers to\" defines nothing");
        assertEquals("\"Fraud\" shall mean a deliberate act of omission or commission.", d.get(0).text());
        assertNull(d.get(0).clause());
    }

    @Test
    void onlyTheDefinitionsPlacesAreRead() {
        String duty = "\"Board\" means nothing here: the NBFC shall report frauds within 14 days.";
        assertEquals(List.of(), DefinitionParser.parse(List.of(para("8", "Chapter III: Reporting", duty))), "not the Preliminary chapter");
        assertEquals(1, DefinitionParser.parse(List.of(new Source("8", "c3", "Chapter III: Reporting", null,
                "\"Group\" means the entities under common control.", true))).size(), "a footnote is read where it is stored");
        assertTrue(DefinitionParser.definitionsPlace(para("2", null, "2. Definitions\nIn these Directions, unless the context otherwise requires")));
    }

    @Test
    void aTermDefinedTwiceKeepsItsFirstDefinition() {
        List<Definition> d = DefinitionParser.parse(List.of(para("3", "Preliminary", "(a) \"Bank\" means a banking company;"),
                para("4", "Preliminary", "(a) \"Bank\" means anything else;")));
        assertEquals(1, d.size());
        assertEquals("3", d.get(0).no());
    }

    @Test
    void theFingerprintIgnoresSpacing() {
        Definition a = new Definition("Board", "3", "c1", null, null, 0, 1, "\"Board\" means  the Board.", false);
        Definition b = new Definition("Board", "3", "c1", null, null, 0, 1, "\"Board\" means the\nBoard.", false);
        Definition c = new Definition("Board", "3", "c1", null, null, 0, 1, "\"Board\" means the committee.", false);
        assertEquals(a.sha(), b.sha());
        assertNotEquals(a.sha(), c.sha());
    }

    @Test
    void wholeWordUse() {
        assertTrue(DefinitionParser.uses("The Board shall approve the policy.", "Board"));
        assertTrue(DefinitionParser.uses("Report to the Boards of all group entities.", "Board"), "a plural counts");
        assertFalse(DefinitionParser.uses("Keep a board-approved plan.", "Board"), "\"board\" in ordinary words is not the term");
        assertFalse(DefinitionParser.uses("The Boardroom shall be secure.", "Board"), "whole words only");
        assertTrue(DefinitionParser.uses("Every regulated entities shall report.", "Regulated Entity"), "a phrase in any case, y to ies");
        assertTrue(DefinitionParser.uses("The CCO shall certify it.", "CCO"));
        assertTrue(DefinitionParser.uses("Large exposure limits apply.", "large exposure"), "a lower-case term may start a sentence");
        assertTrue(DefinitionParser.uses("Report every large\u00a0exposure.", "large exposure"));
        assertFalse(DefinitionParser.uses("Report every exposure.", "large exposure"));
        assertFalse(DefinitionParser.uses(null, "Board"));
        assertEquals(List.of("Board", "CCO"), DefinitionParser.termsUsed(List.of("Board", "Fraud", "CCO"), "The Board", "the CCO shall"));
    }
}
