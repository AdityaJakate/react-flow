package com.eqomply.rbisimplify.versions;

import com.eqomply.rbisimplify.amendment.Amendments;
import com.eqomply.rbisimplify.document.ParagraphVersions;
import com.eqomply.rbisimplify.successor.Successors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The daily keeping of RBI's text in time (job apply-amendments, and after each RBI import run): the first version
 * of any paragraph that has none, amendments applied, paragraphs brought to the text valid today for versions that
 * started or ended lately (duties follow), and where retired duties went.
 */
@Service
public class TextUpkeep {
    private static final Logger log = LoggerFactory.getLogger(TextUpkeep.class);
    /** Versions that started or ended this many days back are looked at again, so a missed day catches up. */
    static final int LOOK_BACK_DAYS = 60;

    private final ParagraphVersions versions;
    private final Amendments amendments;
    private final CurrentText current;
    private final Successors successors;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Map<String, Object> last = Map.of();

    public TextUpkeep(ParagraphVersions versions, Amendments amendments, CurrentText current, Successors successors, Clock clock) {
        this.versions = versions; this.amendments = amendments; this.current = current; this.successors = successors; this.clock = clock;
    }

    /** One run; {@code codes} limits the amendments applied (null: every one). Null when a run is already going. */
    public Map<String, Object> run(Collection<String> codes) {
        if (!running.compareAndSet(false, true)) return null;
        try {
            Map<String, Object> out = new LinkedHashMap<>();
            int created = versions.ensure(null);
            Amendments.Report a = amendments.applyAll(codes);
            CurrentText.Report text = a.text();
            for (Long id : versions.documentsWithChangesAround(LocalDate.now(clock), LOOK_BACK_DAYS)) {
                try {
                    text = text.plus(current.sync(id));
                } catch (RuntimeException e) {
                    log.warn("Bringing document {}'s text up to date failed: {}", id, e.toString());
                }
            }
            Successors.Sweep s = successors.sweep();
            out.put("versionsCreated", created);
            out.put("amendments", a.amendments());
            out.put("applied", a.applied());
            out.put("failed", a.failed());
            out.put("pending", a.pending());
            out.put("alreadyInText", a.alreadyInText());
            out.put("versionsWritten", a.versionsWritten());
            out.put("paragraphsChanged", text.changed());
            out.put("paragraphsInserted", text.inserted());
            out.put("paragraphsDeleted", text.deleted());
            out.put("dutiesReanchored", text.reanchored());
            out.put("dutiesReopened", text.reopened());
            out.put("dutiesRetired", text.retired());
            out.put("successorsDecided", s.decided() + text.successorsDecided());
            out.put("successorsUnknown", s.unknown());
            last = out;
            return out;
        } finally {
            running.set(false);
        }
    }

    public Map<String, Object> last() { return last; }
}
