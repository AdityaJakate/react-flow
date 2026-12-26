package com.eqomply.rbisimplify.jobs;

import com.eqomply.rbisimplify.admin.AppUserRepository;
import com.eqomply.rbisimplify.admin.SecurityConfig;
import com.eqomply.rbisimplify.common.ConflictException;
import com.eqomply.rbisimplify.common.NotFoundException;
import com.eqomply.rbisimplify.jobs.JobRun.Trigger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(JobsController.class)
@Import(SecurityConfig.class)
class JobsControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean JobRunner runner;
    @MockitoBean AppUserRepository users;

    private static JobView job(boolean scheduled, boolean running) {
        JobRun current = running ? JobRun.started(Trigger.MANUAL, "user", Instant.parse("2026-12-26T04:00:00Z")) : null;
        return new JobView("rss-ingest", "Check RBI's feeds", "Reads feeds.", "0 0 */6 * * *", "Every 6 hours",
                scheduled ? Instant.parse("2026-12-26T06:30:00Z") : null, scheduled, true, null, false, running, current, List.of());
    }

    private ResultActions runNow(String id) throws Exception {
        return mvc.perform(post("/api/admin/jobs/" + id + "/run").with(csrf()));
    }

    @Test
    void visitorCannotSeeOrRunJobs() throws Exception {
        mvc.perform(get("/api/admin/jobs")).andExpect(status().isUnauthorized());
        runNow("rss-ingest").andExpect(status().isUnauthorized());
        verifyNoInteractions(runner);
    }

    @Test
    @WithMockUser
    void editorSeesJobsAndWhetherSchedulesAreOn() throws Exception {
        when(runner.views()).thenReturn(List.of(job(false, false)));
        mvc.perform(get("/api/admin/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduledRunsOn").value(false))
                .andExpect(jsonPath("$.jobs[0].id").value("rss-ingest"))
                .andExpect(jsonPath("$.jobs[0].scheduleText").value("Every 6 hours"))
                .andExpect(jsonPath("$.jobs[0].nextRunAt").doesNotExist());
    }

    @Test
    @WithMockUser
    void runWithoutTheCsrfTokenIsRefused() throws Exception {
        mvc.perform(post("/api/admin/jobs/rss-ingest/run")).andExpect(status().isForbidden());
        verifyNoInteractions(runner);
    }

    @Test
    @WithMockUser(username = "asha")
    void runStartsInTheBackground() throws Exception {
        when(runner.start("rss-ingest", Trigger.MANUAL, "asha")).thenReturn(job(true, true));
        runNow("rss-ingest")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.currentRun.trigger").value("MANUAL"))
                .andExpect(jsonPath("$.nextRunAt").value("2026-12-26T06:30:00Z"));
    }

    @Test
    @WithMockUser
    void runWhileBusyIsAConflict() throws Exception {
        when(runner.start(any(), any(), any())).thenThrow(new ConflictException("It's already running."));
        runNow("rss-ingest").andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("It's already running."));
    }

    @Test
    @WithMockUser
    void runOfAJobThatCantRunHereIsAConflictWithTheReason() throws Exception {
        when(runner.start(any(), any(), any())).thenThrow(new ConflictException("No API key is set."));
        runNow("ai-simplify").andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("No API key is set."));
    }

    @Test
    @WithMockUser
    void unknownJobIsNotFound() throws Exception {
        when(runner.start(any(), any(), any())).thenThrow(new NotFoundException("Job nope"));
        runNow("nope").andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Job nope not found"));
    }
}
