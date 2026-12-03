package com.sentinel.service;

public class EventIdConflictException extends RuntimeException {
    public EventIdConflictException(String message) { super(message); }
}
