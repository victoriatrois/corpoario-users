package br.com.corpoario.users.resource;

import java.time.Instant;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.corpoario.users.entity.Account;
import br.com.corpoario.users.entity.AccountRole;
import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.jwt.auth.principal.JWTParser;
import io.smallrye.jwt.auth.principal.ParseException;
import io.smallrye.jwt.build.Jwt;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@QuarkusTestResource(value = TestJwtKeys.class, restrictToAnnotatedClass = true)
class LoginResourceTest {
    private static final String PASSWORD = "a-plaintext-password";
    private static final String PASSWORD_HASH = BcryptUtil.bcryptHash(PASSWORD, 12);

    @Inject
    AccountRepository accounts;

    @Inject
    EntityManager entityManager;

    @Inject
    JWTParser jwtParser;

    @BeforeEach
    @Transactional
    void cleanDatabase() {
        accounts.deleteAll();
    }

    @Test
    void shouldIssueSignedTokenWithAccountClaimsAndOneHourExpiry() throws Exception {
        Account account = new Account("client@example.com", PASSWORD_HASH, AccountRole.CUSTOMER);
        QuarkusTransaction.requiringNew().run(() -> accounts.persist(account));

        String token = login("  Client@Example.COM  ", PASSWORD);
        JsonWebToken parsed = jwtParser.parse(token);

        assertEquals("users", parsed.getIssuer());
        assertEquals(account.getId().toString(), parsed.getSubject());
        assertEquals(Set.of("CUSTOMER"), parsed.getGroups());
        assertEquals(3600, parsed.getExpirationTime() - parsed.getIssuedAtTime());
        assertTrue(parsed.getExpirationTime() > Instant.now().getEpochSecond());
    }

    @Test
    void shouldIssueTheRealArtistRole() throws Exception {
        Account account = new Account("artist@example.com", PASSWORD_HASH, AccountRole.ARTIST);
        QuarkusTransaction.requiringNew().run(() -> accounts.persist(account));

        JsonWebToken parsed = jwtParser.parse(login("artist@example.com", PASSWORD));

        assertEquals(account.getId().toString(), parsed.getSubject());
        assertEquals(Set.of("ARTIST"), parsed.getGroups());
    }

    @Test
    void shouldGiveTheSameFailureForUnknownEmailWrongPasswordAndDisabledAccount() {
        Account account = new Account("client@example.com", PASSWORD_HASH, AccountRole.CUSTOMER);
        Account disabled = new Account("disabled@example.com", PASSWORD_HASH, AccountRole.CUSTOMER);
        QuarkusTransaction.requiringNew().run(() -> {
            accounts.persist(account, disabled);
            accounts.flush();
            entityManager.createNativeQuery("UPDATE user_accounts SET status = 'DISABLED' WHERE id = :id")
                .setParameter("id", disabled.getId())
                .executeUpdate();
        });

        String unknown = rejectedLogin("unknown@example.com", PASSWORD);
        String wrong = rejectedLogin("client@example.com", "wrong-password");
        String inactive = rejectedLogin("disabled@example.com", PASSWORD);

        assertEquals(unknown, wrong);
        assertEquals(unknown, inactive);
        assertFalse(unknown.contains("token"));
    }

    @Test
    void shouldRejectInvalidAndExpiredTokens() {
        String expired = Jwt.issuer("users")
            .subject("test")
            .groups("CUSTOMER")
            .expiresAt(Instant.now().minusSeconds(120))
            .sign();
        String wrongIssuer = Jwt.issuer("other-service").subject("test").groups("CUSTOMER").sign();
        String valid = Jwt.issuer("users").subject("test").groups("CUSTOMER").sign();
        int signatureStart = valid.lastIndexOf('.') + 1;
        String tampered = valid.substring(0, signatureStart)
            + (valid.charAt(signatureStart) == 'A' ? 'B' : 'A')
            + valid.substring(signatureStart + 1);

        assertThrows(ParseException.class, () -> jwtParser.parse(expired));
        assertThrows(ParseException.class, () -> jwtParser.parse(tampered));
        assertThrows(ParseException.class, () -> jwtParser.parse(wrongIssuer));
    }

    @Test
    void shouldRejectPasswordsExceedingBcryptByteLimit() {
        given()
            .contentType(JSON)
            .body(credentials("client@example.com", "é".repeat(37)))
            .when().post("/login")
            .then().statusCode(400);
    }

    private String login(String email, String password) {
        return given()
            .contentType(JSON)
            .body(credentials(email, password))
            .when().post("/login")
            .then().statusCode(200)
            .header("Cache-Control", equalTo("no-store"))
            .extract().path("token");
    }

    private String rejectedLogin(String email, String password) {
        return given()
            .contentType(JSON)
            .body(credentials(email, password))
            .when().post("/login")
            .then().statusCode(401)
            .body("status", equalTo(401))
            .extract().asString();
    }

    private static String credentials(String email, String password) {
        return "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password);
    }
}
