package com.eqomply.rbisimplify.crosswalk;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public: where an old RBI circular went. */
@RestController
public class CrosswalkController {
    private final CrosswalkService crosswalk;

    public CrosswalkController(CrosswalkService crosswalk) { this.crosswalk = crosswalk; }

    /** Old circulars whose reference number or title match {@code q}, each with the Direction that now holds its rules when known. */
    @GetMapping("/api/crosswalk")
    public CrosswalkDtos.Result search(@RequestParam(required = false) String q,
                                       @RequestParam(defaultValue = "" + CrosswalkService.DEFAULT_LIMIT) int limit) {
        return crosswalk.search(q, limit);
    }
}
