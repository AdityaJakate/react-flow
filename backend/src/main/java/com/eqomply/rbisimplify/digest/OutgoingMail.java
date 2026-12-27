package com.eqomply.rbisimplify.digest;

import java.util.Map;

/**
 * An email ready to send: plain text and the same in simple HTML, with extra headers (List-Unsubscribe). Pure data.
 */
public record OutgoingMail(String to, String subject, String text, String html, Map<String, String> headers) {}
