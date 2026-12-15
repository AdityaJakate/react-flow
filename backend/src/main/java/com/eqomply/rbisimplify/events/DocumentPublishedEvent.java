package com.eqomply.rbisimplify.events;

/**
 * Published when a document is created or changed and visible to visitors. A compliance module can listen
 * for it (with @EventListener) to create tasks, alerts or review items without touching RBI Simplify code.
 */
public record DocumentPublishedEvent(String documentCode, String action) {}
