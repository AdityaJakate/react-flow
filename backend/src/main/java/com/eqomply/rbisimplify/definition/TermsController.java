package com.eqomply.rbisimplify.definition;

import com.eqomply.rbisimplify.document.Dtos.TermRef;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** GET /api/documents/{code}/terms (public): the terms a published document defines, each with its address and first 300 characters. */
@RestController
public class TermsController {
    private final TermViews terms;

    public TermsController(TermViews terms) { this.terms = terms; }

    @GetMapping("/api/documents/{code}/terms")
    public List<TermRef> terms(@PathVariable String code) {
        return terms.ofDocument(code);
    }
}
