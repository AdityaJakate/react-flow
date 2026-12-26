package com.eqomply.rbisimplify.common;

/** Something the request asked the server to do went wrong on the server's side. Answered as 500 with the message. */
public class ServerFailureException extends RuntimeException {
    public ServerFailureException(String message) { super(message); }
}
