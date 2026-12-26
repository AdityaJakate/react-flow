package com.eqomply.rbisimplify.activity;

import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityReport;
import com.eqomply.rbisimplify.activity.ActivityDtos.ActivityRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ActivityController {
    private final ActivityService service;

    public ActivityController(ActivityService service) { this.service = service; }

    /** Public. Answers 204 either way, so a page never has anything to show about it. */
    @PostMapping("/api/activity")
    public ResponseEntity<Void> count(@Valid @RequestBody ActivityRequest request, Authentication auth) {
        // Only editors sign in, and their own checking would distort the numbers. Anonymous visitors arrive as null.
        if (auth == null) service.count(request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/admin/activity")
    public ActivityReport report(@RequestParam(defaultValue = "7") int days) { return service.report(days); }
}
