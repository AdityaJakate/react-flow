package com.eqomply.rbisimplify.carveout;

import com.eqomply.rbisimplify.review.ReviewQueue;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * POST /api/admin/obligations/{code}/carve-out {decision: confirm | reject, note?}: an editor confirms that RBI's
 * sentence narrows who the duty covers, or turns it down (with a note). Answers with the duty's review item.
 */
@RestController
@RequestMapping("/api/admin")
public class CarveOutController {
    private final CarveOuts carveOuts;
    private final ReviewQueue queue;

    public CarveOutController(CarveOuts carveOuts, ReviewQueue queue) { this.carveOuts = carveOuts; this.queue = queue; }

    @PostMapping("/obligations/{code}/carve-out")
    public ReviewQueue.ReviewItem decide(@PathVariable String code, @RequestBody(required = false) CarveOuts.Decision body, Authentication a) {
        carveOuts.decide(code, body, a.getName());
        return queue.item(code);
    }
}
