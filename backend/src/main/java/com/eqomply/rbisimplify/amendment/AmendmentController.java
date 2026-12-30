package com.eqomply.rbisimplify.amendment;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** The admin's Amendments page: what applying each amendment to its parent's text did, Retry, and Applied by hand. */
@RestController
@RequestMapping("/api/admin/amendments")
public class AmendmentController {
    private final Amendments amendments;

    public AmendmentController(Amendments amendments) { this.amendments = amendments; }

    @GetMapping
    public Amendments.ListPage list(@RequestParam(required = false) String status, @RequestParam(required = false) String amendment) {
        return amendments.list(status, amendment);
    }

    @PostMapping("/{code}/apply")
    public Amendments.Applied apply(@PathVariable String code) {
        return amendments.retry(code);
    }

    @PostMapping("/{code}/mark-manual")
    public Amendments.Applied markManual(@PathVariable String code, @RequestBody Amendments.ManualRequest body, Authentication a) {
        return amendments.markManual(code, body, a.getName());
    }
}
