package com.lifesaver.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNAUTHORIZED)
public class GoogleReauthRequiredException extends RuntimeException {

    public GoogleReauthRequiredException(String message) {
        super(message);
    }

    public GoogleReauthRequiredException(String message, Throwable cause) {
        super(message, cause);
    }
}
