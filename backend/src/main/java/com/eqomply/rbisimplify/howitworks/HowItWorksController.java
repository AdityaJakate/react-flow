package com.eqomply.rbisimplify.howitworks;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The admin's How it works page: the flow, the parsing rules and the known limits, read from the code. */
@RestController
public class HowItWorksController {
    private final HowItWorksService service;

    public HowItWorksController(HowItWorksService service) { this.service = service; }

    @GetMapping("/api/admin/how-it-works")
    public HowItWorks howItWorks() { return service.describe(); }
}
