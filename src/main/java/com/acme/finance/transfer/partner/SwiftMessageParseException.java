package com.acme.finance.transfer.partner;

import org.json.JSONException;

/**
 * Application-level rejection of a partner SWIFT XML message.
 *
 * <p>Extends {@link JSONException} so existing callers that already handle
 * {@code org.json} parse failures keep compiling/catching correctly, while
 * still giving first-party code a typed exception to distinguish an
 * invalid / unsafe partner payload from other runtime failures.
 */
public class SwiftMessageParseException extends JSONException {

    private static final long serialVersionUID = 1L;

    public SwiftMessageParseException(String message) {
        super(message);
    }

    public SwiftMessageParseException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }
}