package com.tlsim.persistence;

import java.io.IOException;

public class SaveGameException extends IOException {
    public SaveGameException(String message) {
        super(message);
    }

    public SaveGameException(String message, Throwable cause) {
        super(message, cause);
    }
}
