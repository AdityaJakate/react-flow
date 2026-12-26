package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.admin.AdminController;
import com.eqomply.rbisimplify.admin.AppUserRepository;
import com.eqomply.rbisimplify.admin.AuditLog;
import com.eqomply.rbisimplify.admin.AuditLogRepository;
import com.eqomply.rbisimplify.admin.DocumentEditService;
import com.eqomply.rbisimplify.admin.SecurityConfig;
import com.eqomply.rbisimplify.ai.AiSimplifyService;
import com.eqomply.rbisimplify.document.DocumentRepository;
import com.eqomply.rbisimplify.ingest.InboxItemRepository;
import com.eqomply.rbisimplify.ingest.rbi.RbiImportService;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The admin's older run buttons, now going through the shared {@link JobRunner}, keep their answers. */
@WebMvcTest(AdminController.class)
@Import({SecurityConfig.class, AdminJobEndpointsTest.Jobs.class})
class AdminJobEndpointsTest {
    @Autowired MockMvc mvc;
    @Autowired JobRunner runner;
    @Autowired Jobs jobs;
    @MockitoBean AuditLogRepository audit;
    @MockitoBean AppUserRepository users;
    @MockitoBean DocumentRepository documents;
    @MockitoBean DocumentEditService edits;
    @MockitoBean InboxItemRepository inbox;
    @MockitoBean RbiImportService rbiImport;
    @MockitoBean AiSimplifyService ai;

    /** A real runner over fake jobs, whose background runs wait until a test lets them go. */
    @TestConfiguration
    static class Jobs {
        final FakeJob rss = new FakeJob(RssIngestJob.ID);
        final FakeJob rbi = new FakeJob(RbiImportJob.ID);
        final FakeJob aiJob = new FakeJob(AiSimplifyJob.ID);
        final List<Runnable> held = new ArrayList<>();

        @Bean
        JobRunner jobRunner(AuditLogRepository audit) {
            return new JobRunner(List.of(rss, rbi, aiJob), audit, (id, work) -> held.add(work), Clock.systemUTC());
        }

        void finishHeldRuns() {
            List<Runnable> going = List.copyOf(held);
            held.clear();
            going.forEach(Runnable::run);
        }
    }

    @BeforeEach
    void freshJobs() {
        jobs.finishHeldRuns();
        for (FakeJob j : List.of(jobs.rss, jobs.rbi, jobs.aiJob)) {
            j.unavailable = null;
            j.work = () -> JobResult.succeeded("Done", null);
        }
        when(rbiImport.status()).thenReturn(Map.of("withText", 3, "running", false));
        when(ai.status()).thenReturn(Map.of("simplified", 1, "running", false));
    }

    private ResultActions postAs(String path) throws Exception {
        return mvc.perform(post("/api/admin" + path).with(csrf()));
    }

    @Test
    @WithMockUser(username = "asha")
    void refreshAnswersFeedToNewItems() throws Exception {
        jobs.rss.work = () -> RssIngestJob.toResult(Map.of("RBI notifications", 2, "RBI press releases", "failed: timeout"));
        postAs("/inbox/refresh")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$['RBI notifications']").value(2))
                .andExpect(jsonPath("$['RBI press releases']").value("failed: timeout"));
    }

    @Test
    @WithMockUser
    void refreshWhileTheFeedsAreBeingReadIsAConflict() throws Exception {
        runner.start(RssIngestJob.ID, Trigger.MANUAL, "ravi");
        postAs("/inbox/refresh").andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("It's already running."));
    }

    @Test
    @WithMockUser
    void refreshThatFailsBeforeAnyFeedIsAServerError() throws Exception {
        jobs.rss.work = () -> { throw new IllegalStateException("database is down"); };
        postAs("/inbox/refresh")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Reading the feeds failed: database is down"));
    }

    @Test
    @WithMockUser
    void importStartAnswersStatusWithStartedAndRunning() throws Exception {
        postAs("/import/rbi")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.withText").value(3))
                .andExpect(jsonPath("$.started").value(true))
                .andExpect(jsonPath("$.running").value(true));
    }

    @Test
    @WithMockUser
    void importWhileBusyIsNotStarted() throws Exception {
        runner.start(RbiImportJob.ID, Trigger.MANUAL, "ravi");
        postAs("/import/rbi")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.withText").value(3))
                .andExpect(jsonPath("$.started").value(false))
                .andExpect(jsonPath("$.running").value(true));
    }

    @Test
    @WithMockUser
    void aiWhileBusyIsNotStarted() throws Exception {
        runner.start(AiSimplifyJob.ID, Trigger.MANUAL, "ravi");
        postAs("/ai/simplify")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simplified").value(1))
                .andExpect(jsonPath("$.started").value(false))
                .andExpect(jsonPath("$.running").value(true));
    }

    @Test
    @WithMockUser
    void aiThatCantRunHereIsNotStarted() throws Exception {
        jobs.aiJob.unavailable = "No API key is set.";
        postAs("/ai/simplify")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simplified").value(1))
                .andExpect(jsonPath("$.started").value(false))
                .andExpect(jsonPath("$.running").value(false));
        verifyNoInteractions(audit);
    }

    @Test
    @WithMockUser(username = "asha")
    void runByHandWritesAnAuditRow() throws Exception {
        postAs("/ai/simplify").andExpect(jsonPath("$.started").value(true));

        ArgumentCaptor<AuditLog> row = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit).save(row.capture());
        assertEquals("asha", row.getValue().actor);
        assertEquals("RUN_JOB", row.getValue().action);
        assertEquals(AiSimplifyJob.ID, row.getValue().entityId);
    }
}
