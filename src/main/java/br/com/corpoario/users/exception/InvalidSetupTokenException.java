package br.com.corpoario.users.exception;

public class InvalidSetupTokenException extends RuntimeException {

    public InvalidSetupTokenException() {
        super("The setup token is invalid");
    }
}
