package br.com.corpoario.users.resource;

import br.com.corpoario.users.dto.LoginRequest;
import br.com.corpoario.users.dto.LoginResponse;
import br.com.corpoario.users.exception.ErrorResponse;
import br.com.corpoario.users.service.LoginService;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/login")
@Produces(MediaType.APPLICATION_JSON)
public class LoginResource {
    @Inject
    LoginService service;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @APIResponse(responseCode = "200", description = "Signed access token",
        content = @Content(schema = @Schema(implementation = LoginResponse.class)))
    @APIResponse(responseCode = "400", description = "Missing body, malformed JSON, or invalid input",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @APIResponse(responseCode = "401", description = "Invalid credentials",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public Response login(@NotNull(message = "Request body cannot be null") @Valid LoginRequest attempt) {
        return service.authenticate(attempt.email(), attempt.password())
            .map(token -> Response.ok(new LoginResponse(token))
                .header("Cache-Control", "no-store")
                .build())
            .orElseGet(() -> Response.status(Response.Status.UNAUTHORIZED)
                .entity(new ErrorResponse(401, "Invalid credentials", "Invalid email or password"))
                .build());
    }
}
