package epp.lib;

/** A library is broken or two libraries clash. The loader turns this into an EppError at the cite. */
public class LibraryException extends RuntimeException {
    public LibraryException(String message) {
        super(message);
    }
}
