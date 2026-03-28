package com.pulsegrid.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String handleException(Exception e, Model model) {
        logger.error("Unexpected error occurred: {} - {}", e.getClass().getSimpleName(), e.getMessage(), e);
        model.addAttribute("error", "An unexpected error occurred");
        model.addAttribute("message", e.getMessage());
        model.addAttribute("errorType", e.getClass().getSimpleName());
        return "error";
    }

    @ExceptionHandler(NullPointerException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String handleNullPointer(NullPointerException e, Model model) {
        logger.error("Null pointer exception: {} at {}", e.getMessage(),
                     e.getStackTrace().length > 0 ? e.getStackTrace()[0] : "unknown location", e);
        model.addAttribute("error", "A data error occurred");
        model.addAttribute("message", "Please try logging in again");
        model.addAttribute("errorType", "NullPointerException");
        return "error";
    }

    @ExceptionHandler(RuntimeException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String handleRuntimeException(RuntimeException e, Model model) {
        logger.warn("Runtime exception occurred: {}", e.getMessage(), e);
        model.addAttribute("error", "Request failed");
        model.addAttribute("message", e.getMessage());
        model.addAttribute("errorType", "RuntimeException");
        return "error";
    }
}
