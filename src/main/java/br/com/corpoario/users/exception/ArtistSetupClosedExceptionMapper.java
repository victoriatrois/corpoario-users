package br.com.corpoario.users.exception;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class ArtistSetupClosedExceptionMapper implements ExceptionMapper<ArtistSetupClosedException> {

    @Override
    public Response toResponse(ArtistSetupClosedException exception) {
        ErrorResponse body = new ErrorResponse(
            404,
            "Not found",
            exception.getMessage()
        );
        return Response.status(Response.Status.NOT_FOUND)
            .entity(body)
            .type(MediaType.APPLICATION_JSON)
            .build();
    }
}
