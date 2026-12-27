package com.helpdeskpro.exception;

/** The request is valid but clashes with the current state (e.g. an illegal status change). Maps to 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) { super(message); }
}
