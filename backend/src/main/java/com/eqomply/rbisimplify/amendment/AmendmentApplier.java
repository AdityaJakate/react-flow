package com.eqomply.rbisimplify.amendment;

import com.eqomply.rbisimplify.amendment.AmendmentOperation.Kind;
import com.eqomply.rbisimplify.document.VersionAddress;
import com.eqomply.rbisimplify.document.VersionTimeline;
import com.eqomply.rbisimplify.howitworks.PartDescription;
import com.eqomply.rbisimplify.obligation.DueText;
import com.eqomply.rbisimplify.obligation.ParagraphIndex;
import com.eqomply.rbisimplify.obligation.QuoteSpan;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Applies an amendment's operations to its parent's text as it stood on the day the amendment takes effect, one after
 * another, and says what each did. It fails loudly: an operation whose paragraph, part or old words aren't there
 * changes nothing and is reported as failed with a plain reason; only one whose new words are already there, or whose
 * paragraph RBI's text read after that day no longer holds, counts as already in the text. The operations that worked
 * give the new text of each paragraph they changed, the paragraphs they inserted and those they deleted, which the
 * caller writes as new versions. Pure.
 */
public final class AmendmentApplier {
    private AmendmentApplier() {}

    /** One paragraph of the parent's text on the day: its version address and where it sits. */
    public record Para(String address, String chapterCode, String chapterName, int chapterSort, String no, String heading,
                       String body, int sortOrder) {
        Para withBody(String b) { return new Para(address, chapterCode, chapterName, chapterSort, no, heading, b, sortOrder); }
    }

    /**
     * The parent's text on the day the amendment takes effect. {@code readAfter}: RBI's text was read from its page on
     * or after that day, so a paragraph missing from it was most likely already deleted by RBI.
     */
    public record Text(String parentTitle, LocalDate on, List<Para> paras, boolean readAfter) {}

    public enum Status { APPLIED, ALREADY_IN_TEXT, FAILED }

    /** What one operation did. {@code addresses}: the paragraphs it changed, inserted or deleted. */
    public record Result(int index, Status status, String reason, List<String> addresses) {}

    /** A paragraph an operation inserted, after the paragraph at {@code afterAddress}. */
    public record Inserted(Para para, String afterAddress) {}

    /** What every operation did, and the parent's paragraphs that now read otherwise. */
    public record Outcome(List<Result> results, Map<String, String> changed, List<Inserted> inserted, List<String> deleted) {}

    /** Thrown inside one operation: nothing it did stands. */
    private static final class Fail extends RuntimeException {
        Fail(String why) { super(why, null, false, false); }
    }

    private static final class Already extends RuntimeException {
        Already(String why) { super(why, null, false, false); }
    }

    /**
     * @param ops   the operations, each with its index (their place in the amendment)
     */
    public static Outcome apply(Text text, Map<Integer, AmendmentOperation> ops) {
        List<Para> paras = new ArrayList<>(text.paras());
        Map<String, String> original = new LinkedHashMap<>();
        for (Para p : paras) original.put(p.address(), p.body());
        List<Result> results = new ArrayList<>();
        List<Inserted> inserted = new ArrayList<>();
        Set<String> deleted = new LinkedHashSet<>();
        for (var e : ops.entrySet()) {
            List<Para> before = new ArrayList<>(paras);
            List<Inserted> insertedBefore = new ArrayList<>(inserted);
            Set<String> deletedBefore = new LinkedHashSet<>(deleted);
            try {
                List<String> touched = one(text, paras, inserted, deleted, e.getValue());
                results.add(new Result(e.getKey(), Status.APPLIED, null, touched));
            } catch (Already a) {
                restore(paras, before, inserted, insertedBefore, deleted, deletedBefore);
                results.add(new Result(e.getKey(), Status.ALREADY_IN_TEXT, a.getMessage(), List.of()));
            } catch (Fail f) {
                restore(paras, before, inserted, insertedBefore, deleted, deletedBefore);
                results.add(new Result(e.getKey(), Status.FAILED, f.getMessage(), List.of()));
            }
        }
        Map<String, String> changed = new LinkedHashMap<>();
        Set<String> insertedAddresses = new HashSet<>();
        for (Inserted i : inserted) insertedAddresses.add(i.para().address());
        List<Inserted> finalInserted = new ArrayList<>();
        for (Inserted i : inserted) {
            Para now = find(paras, i.para().address());
            if (now != null) finalInserted.add(new Inserted(now, i.afterAddress()));
        }
        for (Para p : paras) {
            if (insertedAddresses.contains(p.address())) continue;
            String was = original.get(p.address());
            if (was != null && !VersionTimeline.sameText(was, p.body())) changed.put(p.address(), p.body());
        }
        deleted.removeIf(insertedAddresses::contains);
        return new Outcome(results, changed, finalInserted, List.copyOf(deleted));
    }

    private static void restore(List<Para> paras, List<Para> before, List<Inserted> inserted, List<Inserted> insertedBefore,
                                Set<String> deleted, Set<String> deletedBefore) {
        paras.clear(); paras.addAll(before);
        inserted.clear(); inserted.addAll(insertedBefore);
        deleted.clear(); deleted.addAll(deletedBefore);
    }

    private static List<String> one(Text text, List<Para> paras, List<Inserted> inserted, Set<String> deleted, AmendmentOperation op) {
        if (op.kind() == Kind.UNREAD) throw new Fail("We couldn't read this instruction, so nothing was changed: " + cut(op.sentence()));
        if (op.target() == null) throw new Fail("The instruction doesn't say which paragraph it changes.");
        String on = DueText.date(text.on());
        return switch (op.kind()) {
            case INSERT_PARAGRAPH -> insertParagraph(text, paras, inserted, op, on);
            case DELETE_PART -> op.part() == null ? deleteParagraph(text, paras, deleted, op, on) : editPart(text, paras, op, on);
            default -> editPart(text, paras, op, on);
        };
    }

    /** A paragraph and the region of it the operation acts on (the whole, or the named part). */
    private record Place(Para para, int start, int end, String part) {}

    private static Place place(Text text, List<Para> paras, String target, String part, String on) {
        ParagraphIndex index = index(paras);
        ParagraphIndex.Resolution r = index.resolve(target);
        String sub = part;
        if (r.status() == ParagraphIndex.Status.NOT_FOUND) {
            // "3(b)" not stored as its own paragraph: paragraph 3, clause (b).
            Matcher m = Pattern.compile("^(.*?\\d[0-9A-Za-z.]*)((?:\\s?\\([0-9A-Za-z]{1,5}\\))+)$").matcher(target.strip());
            if (m.find()) {
                ParagraphIndex.Resolution base = index.resolve(m.group(1));
                if (base.status() == ParagraphIndex.Status.FOUND) {
                    r = base;
                    sub = part == null ? clausesOf(m.group(2)) : part + " of " + clausesOf(m.group(2));
                }
            }
        }
        if (r.status() == ParagraphIndex.Status.AMBIGUOUS)
            throw new Fail("Para " + target + " is in more than one chapter of " + text.parentTitle() + ", and the amendment doesn't say which.");
        if (r.status() != ParagraphIndex.Status.FOUND || r.paragraphs().isEmpty())
            throw new Fail("There is no para " + target + " in " + text.parentTitle() + " as it stood on " + on + ".");
        Para p = byIndexPara(paras, r.paragraphs().get(0));
        if (p == null) throw new Fail("There is no para " + target + " in " + text.parentTitle() + " as it stood on " + on + ".");
        ClauseLocator.Span span = ClauseLocator.locate(p.body(), sub);
        if (span == null) throw new Fail("Para " + target + " has no " + sub + " as it stood on " + on + ".");
        return new Place(p, span.start(), span.end(), sub);
    }

    /** "(b)(ii)" as a part: "sub-clause (ii) of clause (b)". */
    private static String clausesOf(String groups) {
        List<String> labels = new ArrayList<>();
        Matcher m = Pattern.compile("\\(([0-9A-Za-z]{1,5})\\)").matcher(groups);
        while (m.find()) labels.add(m.group(1));
        StringBuilder b = new StringBuilder();
        for (int i = labels.size() - 1; i >= 0; i--) {
            if (b.length() > 0) b.append(" of ");
            b.append(i == 0 ? "clause" : "sub-clause").append(" (").append(labels.get(i)).append(")");
        }
        return b.toString();
    }

    private static List<String> editPart(Text text, List<Para> paras, AmendmentOperation op, String on) {
        Place pl = place(text, paras, op.target(), op.part(), on);
        String body = pl.para().body();
        String region = body.substring(pl.start(), pl.end());
        String where = "para " + op.target() + (pl.part() == null ? "" : ", " + pl.part());
        String next = switch (op.kind()) {
            case SUBSTITUTE_WORDS -> {
                onlyOnceUnlessEverywhere(region, op, where);
                String replaced = replaceAll(region, op.oldWords(), op.newWords());
                if (replaced == null) {
                    boolean newThere = op.newWords() != null && findWhole(region, op.newWords(), 0) != null;
                    // Only RBI's text read after the day shows the change was made; otherwise the old words may be mistyped.
                    if (newThere && text.readAfter())
                        throw new Already("RBI's text read after this took effect already reads '" + cut(op.newWords()) + "' in " + where
                                + ", so no new version was written.");
                    throw new Fail("The words '" + cut(op.oldWords()) + "' are not in " + where + " as it stood on " + on + "."
                            + (newThere ? " The new words '" + cut(op.newWords()) + "' are there: if RBI's text already has this change, mark it applied by hand." : ""));
                }
                yield replaced;
            }
            case INSERT_WORDS -> {
                if (op.oldWords() == null) {
                    if (endsWithWords(region, op.newWords()))
                        throw new Already("RBI's text already ends with '" + cut(op.newWords()) + "' in " + where + ", so no new version was written.");
                    yield joinWords(region, op.newWords());
                }
                QuoteSpan at = findWhole(region, op.oldWords(), 0);
                if (at == null) throw new Fail("The words '" + cut(op.oldWords()) + "' are not in " + where + " as it stood on " + on + ".");
                if (findWhole(region, op.oldWords(), at.end()) != null)
                    throw new Fail("The words '" + cut(op.oldWords()) + "' stand more than once in " + where
                            + ", and the amendment doesn't say after which; nothing was changed.");
                String already = op.before() ? op.newWords() + " " + op.oldWords() : op.oldWords() + " " + op.newWords();
                if (findWhole(region, already, 0) != null)
                    throw new Already("RBI's text already reads '" + cut(already) + "' in " + where + ", so no new version was written.");
                yield op.before() ? region.substring(0, at.start()) + spaced(op.newWords(), region.substring(at.start()))
                        : region.substring(0, at.end()) + spacedAfter(region.substring(0, at.end()), op.newWords()) + region.substring(at.end());
            }
            case DELETE_WORDS -> {
                onlyOnceUnlessEverywhere(region, op, where);
                String removed = replaceAll(region, op.oldWords(), "");
                if (removed == null) throw new Fail("The words '" + cut(op.oldWords()) + "' are not in " + where + " as it stood on " + on + ".");
                yield removed.replaceAll(" {2,}", " ").replaceAll(" ([,;.])", "$1");
            }
            case SUBSTITUTE_PART -> {
                if (op.newText() == null || op.newText().isBlank()) throw new Fail("The new text of " + where + " wasn't found after 'the following'.");
                String nt = pl.part() == null ? withoutOwnNumber(op.newText(), pl.para().no()) : op.newText().strip();
                if (VersionTimeline.sameText(region, nt))
                    throw new Already("RBI's text of " + where + " already reads as the amendment says, so no new version was written.");
                yield nt;
            }
            case INSERT_PART -> {
                if (op.newText() == null || op.newText().isBlank()) throw new Fail("The new text for " + where + " wasn't found after 'the following'.");
                if (QuoteSpan.find(body, op.newText().strip()) != null)
                    throw new Already("RBI's text of para " + op.target() + " already holds the new text, so no new version was written.");
                yield region + "\n" + op.newText().strip();
            }
            case DELETE_PART -> "";
            default -> throw new Fail("This kind of change can't be applied here.");
        };
        String nb = (body.substring(0, pl.start()) + next + body.substring(pl.end())).replaceAll("\n{3,}", "\n\n").strip();
        if (nb.isEmpty()) throw new Fail("The change would leave para " + op.target() + " with no text; an editor should delete the paragraph instead.");
        set(paras, pl.para().withBody(nb));
        return List.of(pl.para().address());
    }

    private static List<String> insertParagraph(Text text, List<Para> paras, List<Inserted> inserted, AmendmentOperation op, String on) {
        if (op.newText() == null || op.newText().isBlank()) throw new Fail("The new paragraph's text wasn't found after 'the following'.");
        String no = op.newNo() != null ? op.newNo() : AmendmentGrammar.leadingNo(op.newText());
        if (no == null) throw new Fail("The amendment doesn't give the new paragraph's number.");
        Place after = place(text, paras, op.target(), null, on);
        String body = withoutOwnNumber(op.newText(), no);
        Para a = after.para();
        for (Para p : paras) {
            if (!Objects.equals(p.chapterCode(), a.chapterCode()) || !ParagraphIndex.key(p.no()).equals(ParagraphIndex.key(no))) continue;
            if (VersionTimeline.sameText(p.body(), body))
                throw new Already("Para " + no + " is already in RBI's text with these words, so no new version was written.");
            throw new Fail("Para " + no + " is already in " + text.parentTitle() + " with other words; the amendment can't insert it again.");
        }
        Para np = new Para(VersionAddress.of(a.chapterCode(), no, a.sortOrder() + 1, 1), a.chapterCode(), a.chapterName(), a.chapterSort(),
                no, null, body, a.sortOrder() + 1);
        int at = paras.indexOf(a);
        paras.add(at + 1, np);
        inserted.add(new Inserted(np, a.address()));
        return List.of(np.address());
    }

    private static List<String> deleteParagraph(Text text, List<Para> paras, Set<String> deleted, AmendmentOperation op, String on) {
        Place pl;
        try {
            pl = place(text, paras, op.target(), null, on);
        } catch (Fail f) {
            if (text.readAfter() && f.getMessage().startsWith("There is no para"))
                throw new Already("Para " + op.target() + " is not in RBI's text read after this took effect, so RBI's text already has it deleted.");
            throw f;
        }
        paras.remove(pl.para());
        deleted.add(pl.para().address());
        return List.of(pl.para().address());
    }

    /**
     * Every place {@code oldWords} stands in {@code region} as whole words replaced by {@code newWords}; null when it
     * stands nowhere. "ten" is not found in "often", nor "5" in "15".
     */
    static String replaceAll(String region, String oldWords, String newWords) {
        if (oldWords == null || oldWords.isBlank()) return null;
        StringBuilder out = new StringBuilder();
        int from = 0;
        boolean any = false;
        for (int guard = 0; guard < 100; guard++) {
            QuoteSpan s = findWhole(region, oldWords, from);
            if (s == null) break;
            any = true;
            out.append(region, from, s.start()).append(newWords == null ? "" : newWords);
            from = s.end();
        }
        return any ? out.append(region, from, region.length()).toString() : null;
    }

    /** RBI's words for a change at every place the old words stand: "wherever they occur", "at both places". */
    private static final Pattern EVERYWHERE = Pattern.compile(
            "\\b(?:wherever\\s+(?:they|it|the\\s+same)\\s+(?:occurs?|appears?)|at\\s+(?:both|all)\\s+(?:the\\s+)?places|at\\s+each\\s+place|throughout)\\b",
            Pattern.CASE_INSENSITIVE);

    /**
     * Old words that stand more than once in the region are changed at every place only when RBI says so ("wherever
     * they occur"); otherwise the amendment doesn't say which, and the operation fails.
     */
    private static void onlyOnceUnlessEverywhere(String region, AmendmentOperation op, String where) {
        QuoteSpan first = findWhole(region, op.oldWords(), 0);
        if (first == null || findWhole(region, op.oldWords(), first.end()) == null) return;
        if (op.sentence() != null && EVERYWHERE.matcher(AmendmentGrammar.withoutQuotes(op.sentence())).find()) return;
        throw new Fail("The words '" + cut(op.oldWords()) + "' stand more than once in " + where
                + ", and the amendment doesn't say which (nor \"wherever they occur\"); nothing was changed.");
    }

    /**
     * The first place at or after {@code from} where {@code words} stand in {@code region} as whole words (ignoring
     * spacing, quote marks and dash kinds): a match that starts or ends inside a word or a number doesn't count.
     */
    static QuoteSpan findWhole(String region, String words, int from) {
        if (region == null || words == null) return null;
        int at = Math.max(0, from);
        while (at <= region.length()) {
            QuoteSpan s = QuoteSpan.find(region.substring(at), words);
            if (s == null) return null;
            int st = at + s.start(), en = at + s.end();
            boolean startOk = st == 0 || !Character.isLetterOrDigit(region.charAt(st - 1)) || !Character.isLetterOrDigit(region.charAt(st));
            boolean endOk = en >= region.length() || !Character.isLetterOrDigit(region.charAt(en)) || !Character.isLetterOrDigit(region.charAt(en - 1));
            if (startOk && endOk) return new QuoteSpan(st, en);
            at = st + 1;
        }
        return null;
    }

    /** The new text without its own number ("7. Every NBFC …" for para 7 gives "Every NBFC …"). */
    static String withoutOwnNumber(String newText, String no) {
        String t = newText.strip();
        String lead = AmendmentGrammar.leadingNo(t);
        if (lead != null && no != null && ParagraphIndex.key(lead).equals(ParagraphIndex.key(no)))
            t = t.replaceFirst("^\\s*(?:para(?:graph)?\\.?\\s*)?" + Pattern.quote(lead) + "\\s*[.)]\\s+", "");
        return t.strip();
    }

    private static boolean endsWithWords(String region, String words) {
        String r = region.strip(), w = words.strip();
        return VersionTimeline.sameText(r.length() >= w.length() ? r.substring(r.length() - w.length()) : r, w);
    }

    private static String joinWords(String region, String words) {
        String r = region.replaceAll("\\s+$", "");
        boolean punct = !words.isEmpty() && ",.;:".indexOf(words.charAt(0)) >= 0;
        String tail = region.substring(r.length());
        return r + (punct ? "" : " ") + words.strip() + tail;
    }

    private static String spaced(String words, String after) {
        return words.strip() + (after.startsWith(" ") ? "" : " ") + after;
    }

    private static String spacedAfter(String before, String words) {
        boolean punct = !words.isEmpty() && ",.;:".indexOf(words.charAt(0)) >= 0;
        return (punct || before.endsWith(" ") ? "" : " ") + words.strip();
    }

    private static ParagraphIndex index(List<Para> paras) {
        List<ParagraphIndex.Para> out = new ArrayList<>();
        for (Para p : paras) out.add(new ParagraphIndex.Para(p.no(), p.chapterCode(), p.chapterName(), p.body()));
        return new ParagraphIndex(out, null);
    }

    private static Para byIndexPara(List<Para> paras, ParagraphIndex.Para ip) {
        for (Para p : paras)
            if (Objects.equals(p.no(), ip.no()) && Objects.equals(p.chapterCode(), ip.chapterCode()) && Objects.equals(p.body(), ip.body())) return p;
        return null;
    }

    private static Para find(List<Para> paras, String address) {
        for (Para p : paras) if (p.address().equals(address)) return p;
        return null;
    }

    private static void set(List<Para> paras, Para p) {
        for (int i = 0; i < paras.size(); i++) if (paras.get(i).address().equals(p.address())) { paras.set(i, p); return; }
    }

    private static String cut(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").strip();
        return t.length() <= 160 ? t : t.substring(0, 159) + "…";
    }

    /** What the admin's How it works page says about this class. Keep it true when the rules above change. */
    @Component
    @Order(47)
    public static final class Description extends PartDescription {
        public Description() {
            super("amendment-applier", "Applying an amendment to its parent's text",
                    "Apply amendments (apply-amendments), and Retry on the admin's Amendments page.",
                    List.of(
                            "The parent's text is taken as it stood on the day the amendment takes effect: its commencement sentence, else its own effective date, else its issue date.",
                            "Operations are applied in the amendment's order, each to the text the ones before it left.",
                            "Old words are found word for word as whole words (\"ten\" is not in \"often\", nor \"5\" in \"15\"), ignoring only spacing, quote marks and dash kinds. When they stand more than once in the paragraph (or the named part), every place is changed only if the amendment says \"wherever they occur\" or the like; otherwise it fails, since it doesn't say which.",
                            "A part is found by its marker at the start of a line or after a colon, semicolon or dash, and runs to the next clause of the same series, or to a proviso or Explanation that starts a line.",
                            "An operation whose paragraph, part or old words aren't there changes nothing and is recorded as failed, with the reason.",
                            "When the paragraph or part already reads exactly as the new text, or RBI's text read after that day already has the new words (or no longer has the paragraph to delete), it is recorded as applied and nothing is written.",
                            "What worked is written as new versions valid from that day; RBI's earlier text stays as the version before it."),
                    List.of(
                            "A part is found by its marker only: a clause written without one, or a list RBI numbered in an unusual way, fails.",
                            "When a paragraph number is used in more than one chapter and the amendment doesn't say which, it fails.",
                            "Old words that stand in more than one place with no \"wherever they occur\" fail and are left to an editor (Applied by hand), even where RBI meant every place."));
        }
    }
}
