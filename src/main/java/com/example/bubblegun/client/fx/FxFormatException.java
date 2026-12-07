package com.example.bubblegun.client.fx;

/** An effect file that cannot be used: it names the file and the place in it that is wrong. */
public final class FxFormatException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String source;

    /**
     * @param source the file (its resource path) the problem is in
     * @param detail what is wrong, and where in the file
     */
    public FxFormatException(String source, String detail) {
        super(source + ": " + detail);
        this.source = source;
    }

    /**
     * @param source the file the problem is in
     * @param detail what is wrong
     * @param cause  the underlying failure
     */
    public FxFormatException(String source, String detail, Throwable cause) {
        super(source + ": " + detail, cause);
        this.source = source;
    }

    /** The file the problem is in. */
    public String source() {
        return source;
    }
}
