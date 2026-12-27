package com.eqomply.rbisimplify.penalty;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public: RBI's penalties with our mapping of who was fined and on what theme, and the verified statutory sections. */
@RestController
public class PenaltiesController {
    private final PenaltiesService penalties;

    public PenaltiesController(PenaltiesService penalties) {
        this.penalties = penalties;
    }

    @GetMapping("/api/penalties")
    public PenaltyDtos.Result list(@RequestParam(required = false) String entityGroup, @RequestParam(required = false) String theme) {
        return penalties.list(blank(entityGroup) ? null : EntityGroup.parse(entityGroup.strip()), blank(theme) ? null : theme.strip());
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
