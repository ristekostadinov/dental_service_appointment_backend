package riste.kostadinov.graduation.project.exceptions;

/** The request is valid, but the current state does not allow it. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
