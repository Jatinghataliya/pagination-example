package com.example.pagination.exception;

public class InvalidCursorException extends RuntimeException {
    public InvalidCursorException() {
        super("Cursor is invalid or does not match the requested filters and sort");
    }
}
