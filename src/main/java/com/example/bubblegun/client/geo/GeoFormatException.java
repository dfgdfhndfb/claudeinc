package com.example.bubblegun.client.geo;

/**
 * A model or animation file that cannot be used: it names the file and what is wrong with it, so the log tells the
 * author exactly where to look.
 */
public final class GeoFormatException extends RuntimeException {

    private final String source;

    /**
     * @param source the file (its resource path) the problem is in
     * @param detail what is wrong, and where in the file
     */
    public GeoFormatException(String source, String detail) {
        super(source + ": " + detail);
        this.source = source;
    }

    /**
     * @param source the file (its resource path) the problem is in
     * @param detail what is wrong, and where in the file
     * @param cause  the underlying failure (a JSON syntax error, say)
     */
    public GeoFormatException(String source, String detail, Throwable cause) {
        super(source + ": " + detail, cause);
        this.source = source;
    }

    /** The file the problem is in. */
    public String source() {
        return source;
    }
}
