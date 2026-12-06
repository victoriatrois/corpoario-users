package br.com.corpoario.users.resource;

import java.util.UUID;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.enums.SecuritySchemeType;
import org.eclipse.microprofile.openapi.annotations.security.SecurityRequirement;
import org.eclipse.microprofile.openapi.annotations.security.SecurityScheme;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import br.com.corpoario.users.entity.AccountRole;
import br.com.corpoario.users.entity.AccountStatus;
import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.security.Authenticated;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

@Path("/internal/artist-authorisation")
@Authenticated
@SecurityScheme(securitySchemeName = "bearerAuth", type = SecuritySchemeType.HTTP,
    scheme = "bearer", bearerFormat = "JWT")
@SecurityRequirement(name = "bearerAuth")
public class ArtistAuthorisationResource {
    @Inject
    JsonWebToken token;

    @Inject
    AccountRepository accounts;

    @GET
    @APIResponse(responseCode = "204", description = "The account is active and can publish")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid")
    @APIResponse(responseCode = "403", description = "The authenticated account cannot publish")
    public Response verify() {
        String subject = token.getSubject();
        if (subject == null) {
            return forbidden();
        }

        UUID accountId;
        try {
            accountId = UUID.fromString(subject);
        } catch (IllegalArgumentException exception) {
            return forbidden();
        }

        boolean allowed = accounts.findByIdOptional(accountId)
            .filter(account -> account.getStatus() == AccountStatus.ACTIVE)
            .filter(account -> account.getRole() == AccountRole.ARTIST)
            .isPresent();

        return (allowed ? Response.noContent() : Response.status(Response.Status.FORBIDDEN))
            .header("Cache-Control", "no-store")
            .build();
    }

    private Response forbidden() {
        return Response.status(Response.Status.FORBIDDEN).header("Cache-Control", "no-store").build();
    }
}
