package com.eqomply.rbisimplify.digest;

/** The weekly email is not set up on this site (a 503). */
public class DigestUnavailableException extends RuntimeException {
    public DigestUnavailableException() { super("Weekly email is not set up on this site."); }
}
