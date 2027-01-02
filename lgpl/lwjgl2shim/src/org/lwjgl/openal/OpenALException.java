package org.lwjgl.openal;

public class OpenALException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public OpenALException() {
    }

    public OpenALException(int error) {
        super("OpenAL error: " + AL10.alGetString(error) + " (" + error + ")");
    }

    public OpenALException(String message) {
        super(message);
    }

    public OpenALException(String message, Throwable cause) {
        super(message, cause);
    }

    public OpenALException(Throwable cause) {
        super(cause);
    }
}
