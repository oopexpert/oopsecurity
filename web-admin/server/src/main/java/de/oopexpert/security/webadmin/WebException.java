package de.oopexpert.security.webadmin;

final class WebException extends RuntimeException {
    final int status;
    final String code;
    WebException(int status, String code, String message) { super(message); this.status = status; this.code = code; }
}
