package com.eqomply.rbisimplify.accuracy;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/accuracy (public): how accurate the register is, as the public Accuracy page shows it. Kept 10 minutes. */
@RestController
public class PublicAccuracyController {
    private final PublicAccuracy accuracy;

    public PublicAccuracyController(PublicAccuracy accuracy) { this.accuracy = accuracy; }

    @GetMapping("/api/accuracy")
    public ResponseEntity<PublicAccuracy.Figures> accuracy() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(PublicAccuracy.CACHE_FOR).cachePublic()).body(accuracy.figures());
    }
}
