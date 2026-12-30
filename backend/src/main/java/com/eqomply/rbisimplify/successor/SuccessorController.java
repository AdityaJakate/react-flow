package com.eqomply.rbisimplify.successor;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** The admin's Successors page: retired duties and where they went. */
@RestController
@RequestMapping("/api/admin/successors")
public class SuccessorController {
    private final Successors successors;

    public SuccessorController(Successors successors) { this.successors = successors; }

    @GetMapping
    public Successors.Page list(@RequestParam(required = false) String state, @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "50") int size) {
        return successors.list(state, page, size);
    }

    @PostMapping("/{code}")
    public Successors.Item decide(@PathVariable String code, @RequestBody Successors.Answer answer, Authentication auth) {
        return successors.decide(code, answer, auth.getName());
    }
}
