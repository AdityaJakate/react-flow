package com.eqomply.rbisimplify.common;

/** The request is fine, but the thing it asks for can't happen right now. The message is shown to the editor as it is. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) { super(message); }
}
