package com.eqomply.rbisimplify.export;

import com.eqomply.rbisimplify.document.ProfileParser;
import com.eqomply.rbisimplify.export.RegisterExport.ExportFile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** Downloads of the register for the reader's answers and scope. Public, like /api/view. */
@RestController
@RequestMapping("/api/export")
public class ExportController {
    static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);
    static final MediaType ICS = new MediaType("text", "calendar", StandardCharsets.UTF_8);

    private final RegisterExport export;
    private final ProfileParser profiles;

    public ExportController(RegisterExport export, ProfileParser profiles) {
        this.export = export; this.profiles = profiles;
    }

    /** The register as CSV for Excel. Unchecked AI duties are left out unless includeUncheckedAi=true. */
    @GetMapping("/register.csv")
    public ResponseEntity<byte[]> csv(@RequestParam(required = false) String profile, @RequestParam(required = false) String scope,
                                      @RequestParam(defaultValue = "false") boolean includeUncheckedAi) {
        return file(export.csv(profiles.parse(profile), scope, includeUncheckedAi), CSV);
    }

    /** The register's dates (fixed due dates, rules taking effect, documents in force later) as an iCalendar file. */
    @GetMapping("/calendar.ics")
    public ResponseEntity<byte[]> ics(@RequestParam(required = false) String profile, @RequestParam(required = false) String scope,
                                      @RequestParam(defaultValue = "false") boolean includeUncheckedAi) {
        return file(export.ics(profiles.parse(profile), scope, includeUncheckedAi), ICS);
    }

    private static ResponseEntity<byte[]> file(ExportFile f, MediaType type) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(f.filename()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(f.body().getBytes(StandardCharsets.UTF_8));
    }
}
