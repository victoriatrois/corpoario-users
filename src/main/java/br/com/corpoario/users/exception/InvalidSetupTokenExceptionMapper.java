package br.com.corpoario.users.exception;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class InvalidSetupTokenExceptionMapper implements ExceptionMapper<InvalidSetupTokenException> {

    @Override
    public Response toResponse(InvalidSetupTokenException exception) {
        ErrorResponse body = new ErrorResponse(
            401,
            "Invalid setup token",
            exception.getMessage()
        );
        return Response.status(Response.Status.UNAUTHORIZED)
            .entity(body)
            .type(MediaType.APPLICATION_JSON)
            .build();
    }
}
