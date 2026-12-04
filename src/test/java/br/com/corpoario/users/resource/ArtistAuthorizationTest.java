package br.com.corpoario.users.resource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
@QuarkusTestResource(value = TestJwtKeys.class, restrictToAnnotatedClass = true)
class ArtistAuthorizationTest {
    private static final String PASSWORD = "a-plaintext-password";
    private static final String ADMIN_PATH = "/test/artist-only";

    @Inject
    AccountRepository accounts;

    @BeforeEach
    @Transactional
    void cleanDatabase() {
        accounts.deleteAll();
    }

    @Test
    void shouldAllowProvisionedArtistAndDenyCustomerAttemptingElevation() {
        given()
            .contentType(JSON)
            .body("""
                {"token":"test-only-setup-token","email":"artist@example.com","password":"%s"}
                """.formatted(PASSWORD))
            .when().post("/admin/artist-setup")
            .then().statusCode(201)
            .body("role", equalTo("ARTIST"));

        given()
            .contentType(JSON)
            .body("""
                {"email":"client@example.com","password":"%s","role":"ARTIST"}
                """.formatted(PASSWORD))
            .when().post("/customers")
            .then().statusCode(201)
            .body("role", equalTo("CUSTOMER"));

        String artistToken = login("artist@example.com");
        String customerToken = login("client@example.com");

        given()
            .auth().oauth2(artistToken)
            .when().get(ADMIN_PATH)
            .then().statusCode(200)
            .body(equalTo("artist access"));

        given()
            .auth().oauth2(customerToken)
            .when().get(ADMIN_PATH)
            .then().statusCode(403);

        given()
            .when().get(ADMIN_PATH)
            .then().statusCode(401);
    }

    private String login(String email) {
        return given()
            .contentType(JSON)
            .body("""
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD))
            .when().post("/login")
            .then().statusCode(200)
            .extract().path("token");
    }

    @Path("/test/artist-only")
    public static class ArtistOnlyResource {
        @GET
        @RolesAllowed("ARTIST")
        public String get() {
            return "artist access";
        }
    }
}
