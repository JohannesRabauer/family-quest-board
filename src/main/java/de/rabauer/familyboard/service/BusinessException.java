package de.rabauer.familyboard.service;

/** A rule violation shown to the user; the message is a key of the message bundle. */
public class BusinessException extends RuntimeException {

    public BusinessException(String messageKey) {
        super(messageKey);
    }

    public String key() {
        return getMessage();
    }
}
