package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.document.ProfileParser;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** Public: RBI's list of returns, with the duties that name each, and the checked due dates as a calendar. */
@RestController
public class ReturnsController {
    private final ReturnsService returns;
    private final ProfileParser profiles;

    public ReturnsController(ReturnsService returns, ProfileParser profiles) {
        this.returns = returns; this.profiles = profiles;
    }

    @GetMapping("/api/returns")
    public ReturnDtos.Result list(@RequestParam(required = false) String profile) {
        return returns.list(profiles.parse(profile));
    }

    static final MediaType ICS = new MediaType("text", "calendar", StandardCharsets.UTF_8);

    /** Returns with an editor-checked due rule that gives exact dates, as repeating calendar events. */
    @GetMapping("/api/export/returns.ics")
    public ResponseEntity<byte[]> calendar(@RequestParam(required = false) String profile) {
        return ResponseEntity.ok().contentType(ICS)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("rbi-returns.ics").build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(returns.calendar(profiles.parse(profile)).getBytes(StandardCharsets.UTF_8));
    }
}
