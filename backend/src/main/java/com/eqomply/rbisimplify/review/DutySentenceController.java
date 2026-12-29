package com.eqomply.rbisimplify.review;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** A document's duty sentences and how editors settle the possible missed duties among them. */
@RestController
@RequestMapping("/api/admin/documents/{code}/duty-sentences")
public class DutySentenceController {
    private final DutySentences sentences;

    public DutySentenceController(DutySentences sentences) { this.sentences = sentences; }

    /** {@code state}: open, added, covered, no_duty, or all (the default). */
    @GetMapping
    public DutySentences.Page list(@PathVariable String code, @RequestParam(required = false) String state) {
        return sentences.list(code, state);
    }

    @PostMapping("/{id}/disposition")
    public DutySentences.View decide(@PathVariable String code, @PathVariable long id, @RequestBody DutySentences.DispositionRequest body,
                                     Authentication a) {
        return sentences.decide(code, id, body, a.getName());
    }
}
