package com.eqomply.rbisimplify.faq;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public: search RBI's FAQs, or list one FAQ page's questions. */
@RestController
public class FaqController {
    private final FaqService faqs;

    public FaqController(FaqService faqs) { this.faqs = faqs; }

    @GetMapping("/api/faqs")
    public FaqDtos.FaqSearchResult search(@RequestParam(required = false) String q, @RequestParam(required = false) String faq,
                                          @RequestParam(defaultValue = "" + FaqService.DEFAULT_LIMIT) int limit) {
        return faqs.search(q, faq, limit);
    }
}
