package com.eqomply.rbisimplify.admin;

import com.eqomply.rbisimplify.admin.DocumentDependencies.Dependencies;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** What hangs on a document, shown on its edit page and before Delete. */
@RestController
public class DocumentDependenciesController {
    private final DocumentDependencies dependencies;

    public DocumentDependenciesController(DocumentDependencies dependencies) { this.dependencies = dependencies; }

    @GetMapping("/api/admin/documents/{code}/dependencies")
    public Dependencies dependencies(@PathVariable String code) { return dependencies.of(code); }
}
