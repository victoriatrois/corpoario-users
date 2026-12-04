package br.com.corpoario.users.resource;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;

import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
@TestProfile(ArtistSetupUnconfiguredTest.WithoutSetupToken.class)
class ArtistSetupUnconfiguredTest {

    public static class WithoutSetupToken implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("artist.setup-token", "");
        }
    }

    @Inject
    AccountRepository accounts;

    @BeforeEach
    @Transactional
    void cleanDatabase() {
        accounts.deleteAll();
    }

    @Test
    void shouldAnswerNotFoundWhenNoSetupTokenIsConfigured() {
        given()
            .contentType(JSON)
            .body("{\"token\": \"anything\", \"email\": \"artist@example.com\", \"password\": \"a-plaintext-password\"}")
            .when().post("/admin/artist-setup")
            .then()
            .statusCode(404)
            .body("error", equalTo("Not found"));

        assertEquals(0, accounts.count());
    }
}
