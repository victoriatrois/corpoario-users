package br.com.corpoario.users.resource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.corpoario.users.entity.Account;
import br.com.corpoario.users.entity.AccountRole;
import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class ArtistSetupResourceTest {
    static final String TOKEN = "test-only-setup-token";
    private static final String PASSWORD = "a-plaintext-password";

    @Inject
    AccountRepository accounts;

    @Inject
    EntityManager entityManager;

    @BeforeEach
    @Transactional
    void cleanDatabase() {
        accounts.deleteAll();
    }

    @Test
    void shouldCreateTheArtistAccountWithoutExposingCredentials() {
        given()
            .contentType(JSON)
            .body(setup(TOKEN, "  Artist@Example.COM  ", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(201)
            .body("id", notNullValue())
            .body("email", equalTo("artist@example.com"))
            .body("role", equalTo("ARTIST"))
            .body("status", equalTo("ACTIVE"))
            .body("token", nullValue())
            .body("password", nullValue())
            .body("passwordHash", nullValue());

        List<Account> stored = accounts.listAll();
        assertEquals(1, stored.size());
        assertEquals(AccountRole.ARTIST, stored.get(0).getRole());
    }

    @Test
    void shouldPersistOnlyAStrongHashAndNeitherPasswordNorToken() {
        given()
            .contentType(JSON)
            .body(setup(TOKEN, "artist@example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(201);

        String storedHash = QuarkusTransaction.requiringNew().<String>call(() -> (String) entityManager
            .createNativeQuery("select password_hash from user_accounts")
            .getSingleResult());

        assertTrue(storedHash.startsWith("$2a$12$"));
        assertFalse(storedHash.contains(PASSWORD));
        assertTrue(BcryptUtil.matches(PASSWORD, storedHash));
    }

    @Test
    void shouldRejectAWrongTokenWithoutCreatingAnything() {
        given()
            .contentType(JSON)
            .body(setup("wrong-token", "artist@example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(401)
            .body("status", equalTo(401))
            .body("error", equalTo("Invalid setup token"))
            .body("message", equalTo("The setup token is invalid"));

        assertEquals(0, accounts.count());
    }

    @Test
    void shouldCloseSetupOnceAnArtistExists() {
        given()
            .contentType(JSON)
            .body(setup(TOKEN, "artist@example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(201);

        given()
            .contentType(JSON)
            .body(setup(TOKEN, "outra@example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(404)
            .body("status", equalTo(404))
            .body("error", equalTo("Not found"));

        assertEquals(1, accounts.count());
    }

    @Test
    void shouldNotRevealWhetherTheTokenIsCorrectOnceSetupIsClosed() {
        given()
            .contentType(JSON)
            .body(setup(TOKEN, "artist@example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(201);

        given()
            .contentType(JSON)
            .body(setup("wrong-token", "outra@example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(404);
    }

    @Test
    void shouldNotElevateAnExistingCustomerAccount() {
        given()
            .contentType(JSON)
            .body("{\"email\": \"client@example.com\", \"password\": \"%s\"}".formatted(PASSWORD))
            .when().post("/customers")
            .then()
            .statusCode(201);

        given()
            .contentType(JSON)
            .body(setup(TOKEN, "Client@Example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(409)
            .body("error", equalTo("Email already registered"));

        List<Account> stored = accounts.listAll();
        assertEquals(1, stored.size());
        assertEquals(AccountRole.CUSTOMER, stored.get(0).getRole());
    }

    @Test
    void shouldNotLetPublicRegistrationCreateAnArtistAfterSetup() {
        given()
            .contentType(JSON)
            .body(setup(TOKEN, "artist@example.com", PASSWORD))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(201);

        given()
            .contentType(JSON)
            .body("{\"email\": \"intruso@example.com\", \"password\": \"%s\", \"role\": \"ARTIST\"}".formatted(PASSWORD))
            .when().post("/customers")
            .then()
            .statusCode(201)
            .body("role", equalTo("CUSTOMER"));

        assertEquals(1, accounts.count("role", AccountRole.ARTIST));
    }

    @Test
    void shouldCreateOnlyOneArtistWhenSetupsRunConcurrently() throws Exception {
        try (var executor = Executors.newFixedThreadPool(4)) {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                String email = "artist" + i + "@example.com";
                results.add(executor.submit(() -> given()
                    .contentType(JSON)
                    .body(setup(TOKEN, email, PASSWORD))
                    .when().post("/admin/artist-setup")
                    .statusCode()));
            }

            List<Integer> statuses = new ArrayList<>();
            for (var result : results) {
                statuses.add(result.get());
            }

            assertEquals(1, statuses.stream().filter(status -> status == 201).count());
            assertTrue(statuses.stream().filter(status -> status != 201).allMatch(status -> status == 404));
        }

        assertEquals(1, accounts.count("role", AccountRole.ARTIST));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"email\": \"artist@example.com\", \"password\": \"a-plaintext-password\"}",
        "{\"token\": \"   \", \"email\": \"artist@example.com\", \"password\": \"a-plaintext-password\"}",
        "{\"token\": \"test-only-setup-token\", \"password\": \"a-plaintext-password\"}",
        "{\"token\": \"test-only-setup-token\", \"email\": \"not-an-email\", \"password\": \"a-plaintext-password\"}",
        "{\"token\": \"test-only-setup-token\", \"email\": \"artist@example.com\"}",
        "{\"token\": \"test-only-setup-token\", \"email\": \"artist@example.com\", \"password\": \"short\"}",
        "null",
        "{not json"
    })
    void shouldRejectInvalidInputWithoutPersistingAnything(String body) {
        given()
            .contentType(JSON)
            .body(body)
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(400);

        assertEquals(0, accounts.count());
    }

    @Test
    void shouldRejectPasswordOver72Bytes() {
        given()
            .contentType(JSON)
            .body(setup(TOKEN, "artist@example.com", "é".repeat(37)))
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(400);

        assertEquals(0, accounts.count());
    }

    private static String setup(String token, String email, String password) {
        return "{\"token\": \"%s\", \"email\": \"%s\", \"password\": \"%s\"}".formatted(token, email, password);
    }
}
