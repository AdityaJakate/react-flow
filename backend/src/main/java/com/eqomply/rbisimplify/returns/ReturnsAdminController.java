package com.eqomply.rbisimplify.returns;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Editors set when each return is due, from the paragraph that says so. The list is the public GET /api/returns. */
@RestController
@RequestMapping("/api/admin/returns")
public class ReturnsAdminController {
    private final ReturnDues dues;
    private final ReturnsService returns;

    public ReturnsAdminController(ReturnDues dues, ReturnsService returns) {
        this.dues = dues; this.returns = returns;
    }

    @PutMapping("/{id}/due")
    public ReturnDtos.ReturnRow setDue(@PathVariable long id, @RequestBody ReturnDues.Request body, Authentication a) {
        dues.set(id, body, a.getName());
        return returns.one(id);
    }

    @DeleteMapping("/{id}/due")
    public ResponseEntity<Void> clearDue(@PathVariable long id, Authentication a) {
        dues.clear(id, a.getName());
        return ResponseEntity.noContent().build();
    }
}
