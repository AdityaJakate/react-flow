package com.eqomply.rbisimplify.common;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Error bodies carry the text under both "error" (read by the existing pages) and "message" (read by newer ones). */
@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<Map<String, String>> notFound(NotFoundException e) { return body(HttpStatus.NOT_FOUND, e); }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<Map<String, String>> conflict(ConflictException e) { return body(HttpStatus.CONFLICT, e); }

    @ExceptionHandler(ServerFailureException.class)
    ResponseEntity<Map<String, String>> failed(ServerFailureException e) { return body(HttpStatus.INTERNAL_SERVER_ERROR, e); }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class})
    ResponseEntity<Map<String, String>> bad(Exception e) { return body(HttpStatus.BAD_REQUEST, e); }

    private static ResponseEntity<Map<String, String>> body(HttpStatus status, Exception e) {
        String text = String.valueOf(e.getMessage());
        return ResponseEntity.status(status).body(Map.of("error", text, "message", text));
    }
}
