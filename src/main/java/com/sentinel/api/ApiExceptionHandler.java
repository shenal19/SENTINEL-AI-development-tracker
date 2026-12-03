package com.sentinel.api;

import com.sentinel.service.EventIdConflictException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleValidation(MethodArgumentNotValidException ex) {
        return Map.of("error", "INVALID_REQUEST", "message", "Required event fields are missing or invalid.");
    }

    @ExceptionHandler(EventIdConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleConflict(EventIdConflictException ex) {
        return Map.of("error", "EVENT_ID_CONFLICT", "message", ex.getMessage());
    }
}
