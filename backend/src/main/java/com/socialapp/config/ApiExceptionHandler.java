package com.socialapp.config;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, String>> uploadTooLarge() {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(Map.of("message", "Plik jest zbyt duży. Maksymalny rozmiar to 5 MB."));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    ResponseEntity<Map<String, String>> missingUpload(
            MissingServletRequestPartException exception, HttpServletRequest request) {
        var contentType = request.getContentType();
        var multipartRequest = request instanceof MultipartHttpServletRequest multipart ? multipart : null;
        logger.warn("Missing multipart part '{}' for {} {} (multipart: {}, content length: {}, "
                        + "file parts: {}, expected text field present: {})",
                exception.getRequestPartName(), request.getMethod(), request.getRequestURI(),
                contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).startsWith("multipart/"),
                request.getContentLengthLong(),
                multipartRequest == null ? 0 : multipartRequest.getFileMap().size(),
                request.getParameterMap().containsKey(exception.getRequestPartName()));
        return ResponseEntity.badRequest().body(Map.of(
                "message", "Nie otrzymano pliku. Wybierz go ponownie i spróbuj jeszcze raz."));
    }

    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<Map<String, String>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", "Nieprawidłowy e-mail lub hasło"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> invalidRequest(MethodArgumentNotValidException exception) {
        var message = exception.getBindingResult().getFieldErrors().stream()
                .findFirst().map(error -> error.getDefaultMessage())
                .orElse("Nieprawidłowe dane");
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
}
