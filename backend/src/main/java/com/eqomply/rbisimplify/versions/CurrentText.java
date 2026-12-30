package com.eqomply.rbisimplify.versions;

import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.document.ParagraphVersions;
import com.eqomply.rbisimplify.document.ParagraphVersionsChanged;
import com.eqomply.rbisimplify.document.StoredVersion;
import com.eqomply.rbisimplify.review.DutiesChanged;
import com.eqomply.rbisimplify.review.DutyTextFollowUp;
import com.eqomply.rbisimplify.successor.Successors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

/**
 * Brings a document's stored paragraphs to the text valid today ({@link ParagraphVersions#syncCurrent}), then has its
 * duties follow ({@link DutyTextFollowUp}) and works out where retired ones went ({@link Successors}). One transaction
 * of its own per document; {@link ParagraphVersionsChanged} is published once it commits. Call it after the versions
 * it reads have been committed.
 */
@Service
public class CurrentText {
    private static final Logger log = LoggerFactory.getLogger(CurrentText.class);

    private final ParagraphVersions versions;
    private final DutyTextFollowUp followUp;
    private final Successors successors;
    private final DocumentRepository documents;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final Clock clock;

    public CurrentText(ParagraphVersions versions, DutyTextFollowUp followUp, Successors successors, DocumentRepository documents,
                       ApplicationEventPublisher events, PlatformTransactionManager txm, Clock clock) {
        this.versions = versions; this.followUp = followUp; this.successors = successors; this.documents = documents;
        this.events = events; this.clock = clock;
        this.tx = new TransactionTemplate(txm);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** What bringing one document up to date did. */
    public record Report(int changed, int inserted, int deleted, int reanchored, int reopened, int retired, int successorsDecided) {
        public static final Report NONE = new Report(0, 0, 0, 0, 0, 0, 0);

        public Report plus(Report o) {
            return new Report(changed + o.changed, inserted + o.inserted, deleted + o.deleted, reanchored + o.reanchored,
                    reopened + o.reopened, retired + o.retired, successorsDecided + o.successorsDecided);
        }
    }

    /** Today's text for one document; nothing happens when it is already today's. */
    public Report sync(long documentId) {
        LocalDate today = LocalDate.now(clock);
        List<ParagraphVersionsChanged> toPublish = new ArrayList<>();
        Report r = tx.execute(s -> {
            List<ParagraphVersions.Synced> synced = versions.syncCurrent(documentId, today);
            if (synced.isEmpty()) return Report.NONE;
            DutyTextFollowUp.Report f = followUp.follow(documentId, synced);
            int decided = 0;
            if (!f.retired().isEmpty()) {
                List<Successors.Deleted> deleted = new ArrayList<>();
                for (DutyTextFollowUp.Retired x : f.retired()) {
                    String code = StoredVersion.amendmentCodeOf(x.cause());
                    Long cause = code == null ? null : documents.findByCode(code).map(d -> d.id).orElse(null);
                    deleted.add(new Successors.Deleted(x.code(), documentId, x.on(), cause));
                }
                decided = successors.decideDeleted(deleted).decided();
            }
            if (f.reanchored() + f.reopened() + f.unchecked() + f.retired().size() > 0) events.publishEvent(new DutiesChanged(documentId));
            String code = documents.findById(documentId).map(d -> d.code).orElse(null);
            Map<String, List<ParagraphVersionsChanged.Change>> byCause = new LinkedHashMap<>();
            for (ParagraphVersions.Synced x : synced) byCause.computeIfAbsent(x.cause(), k -> new ArrayList<>()).add(x.change());
            byCause.forEach((cause, changes) -> toPublish.add(new ParagraphVersionsChanged(documentId, code, cause, changes)));
            int changed = 0, inserted = 0, deletedN = 0;
            for (ParagraphVersions.Synced x : synced) switch (x.change().kind()) {
                case ParagraphVersionsChanged.Change.CHANGED -> changed++;
                case ParagraphVersionsChanged.Change.INSERTED -> inserted++;
                default -> deletedN++;
            }
            return new Report(changed, inserted, deletedN, f.reanchored(), f.reopened(), f.retired().size(), decided);
        });
        publishAfterCommit(toPublish);
        return r == null ? Report.NONE : r;
    }

    /** The events once every surrounding transaction has committed (now, when none is open). */
    private void publishAfterCommit(List<ParagraphVersionsChanged> changes) {
        if (changes.isEmpty()) return;
        Runnable publish = () -> changes.forEach(e -> {
            try {
                events.publishEvent(e);
            } catch (RuntimeException ex) {
                log.warn("A listener of paragraph version changes failed for {}: {}", e.documentCode(), ex.toString());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { publish.run(); }
            });
        } else publish.run();
    }
}
