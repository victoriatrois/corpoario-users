package br.com.corpoario.users.exception;

public class ArtistSetupClosedException extends RuntimeException {

    public ArtistSetupClosedException() {
        super("Resource not found");
    }
}
