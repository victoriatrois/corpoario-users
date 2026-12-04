package br.com.corpoario.users.resource;

import br.com.corpoario.users.dto.ArtistResponse;
import br.com.corpoario.users.dto.ArtistSetupRequest;
import br.com.corpoario.users.entity.Account;
import br.com.corpoario.users.exception.ErrorResponse;
import br.com.corpoario.users.service.ArtistSetupService;

import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

@Path("/admin/artist-setup")
@Produces(MediaType.APPLICATION_JSON)
public class ArtistSetupResource {

    @Inject
    ArtistSetupService service;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @APIResponse(responseCode = "201", description = "Artist account created with the ARTIST role",
        content = @Content(schema = @Schema(implementation = ArtistResponse.class)))
    @APIResponse(responseCode = "400", description = "Missing body, malformed JSON, or invalid token, email or password",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @APIResponse(responseCode = "401", description = "The setup token is wrong",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @APIResponse(responseCode = "404", description = "Setup is closed: no token is configured or an artist account already exists",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @APIResponse(responseCode = "409", description = "An account with this email already exists",
        content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public Response setUp(@NotNull(message = "Request body cannot be null") @Valid ArtistSetupRequest request) {
        Account account = service.setUp(request.token(), request.email(), request.password());

        return Response.status(Response.Status.CREATED)
            .entity(toResponse(account))
            .build();
    }

    private ArtistResponse toResponse(Account account) {
        return new ArtistResponse(
            account.getId(),
            account.getEmail(),
            account.getRole(),
            account.getStatus(),
            account.getCreatedAt());
    }
}
