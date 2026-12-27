package com.eqomply.rbisimplify.activity;

import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityReport;
import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityRequest;
import com.eqomply.rbisimplify.activity.ActivityDtos.EntityTypeClicks;
import com.eqomply.rbisimplify.activity.ActivityDtos.EntityTypeRow;
import com.eqomply.rbisimplify.admin.AppUserRepository;
import com.eqomply.rbisimplify.admin.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ActivityController.class)
@Import(SecurityConfig.class)
class ActivityControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean ActivityService service;
    @MockitoBean AppUserRepository users;

    private static final String OPEN = """
            {"action": "OPEN_DOCUMENT", "documentCode": "md-1", "firstToday": true}""";

    private org.springframework.test.web.servlet.ResultActions send(String body) throws Exception {
        return mvc.perform(post("/api/activity").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void visitorClickIsCounted() throws Exception {
        send(OPEN).andExpect(status().isNoContent());
        verify(service).count(any());
    }

    @Test
    @WithMockUser
    void editorClickIsNotCounted() throws Exception {
        send(OPEN).andExpect(status().isNoContent());
        verify(service, never()).count(any());
    }

    @Test
    void refusesAClickWithoutTheCsrfToken() throws Exception {
        mvc.perform(post("/api/activity").contentType(MediaType.APPLICATION_JSON).content(OPEN)).andExpect(status().isForbidden());
        verify(service, never()).count(any());
    }

    @Test
    void refusesAnUnknownAction() throws Exception {
        send("""
                {"action": "DELETE_ALL", "documentCode": "md-1"}""").andExpect(status().isBadRequest());
        verify(service, never()).count(any());
    }

    @Test
    void refusesAnUnknownTab() throws Exception {
        send("""
                {"action": "OPEN_TAB", "documentCode": "md-1", "tab": "x"}""").andExpect(status().isBadRequest());
        verify(service, never()).count(any());
    }

    @Test
    void visitorCannotReadTheReport() throws Exception {
        mvc.perform(get("/api/admin/activity")).andExpect(status().isUnauthorized());
        verify(service, never()).report(anyInt());
    }

    @Test
    @WithMockUser
    void editorReadsTheReport() throws Exception {
        when(service.report(7, null)).thenReturn(new ActivityReport(List.of(), List.of()));
        mvc.perform(get("/api/admin/activity")).andExpect(status().isOk());
        verify(service).report(7, null);
    }

    @Test
    @WithMockUser
    void editorNarrowsTheReportToAnEntityTypeOverAllTime() throws Exception {
        when(service.report(0, "NBFC")).thenReturn(new ActivityReport(List.of(), List.of()));
        mvc.perform(get("/api/admin/activity").param("days", "0").param("entityType", "NBFC")).andExpect(status().isOk());
        verify(service).report(0, "NBFC");
    }

    @Test
    void visitorClickCarriesTheEntityTypeTheyPicked() throws Exception {
        send("""
                {"action": "OPEN_DOCUMENT", "documentCode": "md-1", "firstToday": true, "entityType": "NBFC"}""")
                .andExpect(status().isNoContent());
        verify(service).count(new ActivityRequest(ActivityAction.OPEN_DOCUMENT, "md-1", null, true, "NBFC"));
    }

    @Test
    void refusesAnEntityTypeLongerThan30() throws Exception {
        send("""
                {"action": "OPEN_DOCUMENT", "documentCode": "md-1", "entityType": "%s"}""".formatted("x".repeat(31)))
                .andExpect(status().isBadRequest());
        verify(service, never()).count(any());
    }

    @Test
    void takesAnEntityTypeOfExactly30() throws Exception {
        String thirty = "x".repeat(30);
        send("""
                {"action": "OPEN_DOCUMENT", "documentCode": "md-1", "entityType": "%s"}""".formatted(thirty))
                .andExpect(status().isNoContent());
        verify(service).count(new ActivityRequest(ActivityAction.OPEN_DOCUMENT, "md-1", null, false, thirty));
    }

    @Test
    void visitorCannotReadTheEntityTypeTable() throws Exception {
        mvc.perform(get("/api/admin/activity/entity-types")).andExpect(status().isUnauthorized());
        verify(service, never()).byEntityType();
    }

    @Test
    @WithMockUser
    void editorReadsTheEntityTypeTable() throws Exception {
        when(service.byEntityType()).thenReturn(new EntityTypeClicks(List.of(1, 7, 30, 90, 0),
                List.of(new EntityTypeRow(null, "Not picked yet", List.of(1L, 1L, 1L, 1L, 1L), List.of(2L, 2L, 2L, 2L, 2L),
                        List.of(0L, 0L, 0L, 0L, 0L)))));
        mvc.perform(get("/api/admin/activity/entity-types")).andExpect(status().isOk())
                .andExpect(jsonPath("$.periods[4]").value(0))
                .andExpect(content().string(containsString("\"entityType\":null"))) // sent as null, not left out
                .andExpect(jsonPath("$.rows[0].name").value("Not picked yet"))
                .andExpect(jsonPath("$.rows[0].opens[0]").value(2));
    }
}
