package com.example.sagademo.saga.choreography;

final class Errors {

    private Errors() {
    }

    static String message(Throwable error) {
        if (error == null) {
            return "unknown error";
        }
        String message = error.getMessage();
        return message == null || message.isBlank()
                ? error.getClass().getSimpleName()
                : message;
    }
}
