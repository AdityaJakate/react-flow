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

    /**
     * The register as CSV for Excel. AI drafts are always left out (includeUncheckedAi is ignored, as on the calendar);
     * the first line says how many lines were left out and why, and the Label column says what each line passed.
     */
    @GetMapping("/register.csv")
    public ResponseEntity<byte[]> csv(@RequestParam(required = false) String profile, @RequestParam(required = false) String scope,
                                      @RequestParam(defaultValue = "false") boolean includeUncheckedAi) {
        return file(export.csv(profiles.parse(profile), scope, includeUncheckedAi), CSV);
    }

    /**
     * The register's dates (fixed due dates, rules taking effect, documents in force later) as an iCalendar file. AI
     * drafts are always left out (includeUncheckedAi is ignored here), and returns, prohibitions, board approvals and
     * penalised themes wait for an editor's check; the calendar's description says how many lines were left out.
     */
    @GetMapping("/calendar.ics")
    public ResponseEntity<byte[]> ics(@RequestParam(required = false) String profile, @RequestParam(required = false) String scope,
                                      @RequestParam(defaultValue = "false") boolean includeUncheckedAi) {
        return file(export.ics(profiles.parse(profile), scope, includeUncheckedAi), ICS);
    }

    /**
     * The register's changes after {@code since} (a day such as 2026-12-01, or an instant) as CSV, newest first, with
     * "Replaced by" for duties that no longer apply. AI drafts are left out.
     */
    @GetMapping("/changes.csv")
    public ResponseEntity<byte[]> changes(@RequestParam(required = false) String profile, @RequestParam(required = false) String scope,
                                          @RequestParam(required = false) String since) {
        return file(export.changesCsv(profiles.parse(profile), scope, since), CSV);
    }

    private static ResponseEntity<byte[]> file(ExportFile f, MediaType type) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(f.filename()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(f.body().getBytes(StandardCharsets.UTF_8));
    }
}
