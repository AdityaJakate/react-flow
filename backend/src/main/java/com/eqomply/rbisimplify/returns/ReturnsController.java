package com.eqomply.rbisimplify.returns;

import com.eqomply.rbisimplify.document.ProfileParser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public: RBI's list of returns, with the duties that name each. */
@RestController
public class ReturnsController {
    private final ReturnsService returns;
    private final ProfileParser profiles;

    public ReturnsController(ReturnsService returns, ProfileParser profiles) {
        this.returns = returns; this.profiles = profiles;
    }

    @GetMapping("/api/returns")
    public ReturnDtos.Result list(@RequestParam(required = false) String profile) {
        return returns.list(profiles.parse(profile));
    }
}
