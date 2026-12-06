package br.com.corpoario.users.resource;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.com.corpoario.users.entity.Account;
import br.com.corpoario.users.entity.AccountRole;
import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.jwt.build.Jwt;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.isEmptyString;

@QuarkusTest
@QuarkusTestResource(value = TestJwtKeys.class, restrictToAnnotatedClass = true)
class ArtistAuthorisationResourceTest {
    private static final String PATH = "/internal/artist-authorisation";
    private static final String PASSWORD_HASH = BcryptUtil.bcryptHash("a-plaintext-password", 12);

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
    void shouldAuthoriseActiveArtistWithLoginToken() {
        Account artist = createAccount("artist@example.com", AccountRole.ARTIST);

        given().auth().oauth2(login(artist.getEmail()))
            .when().get(PATH)
            .then().statusCode(204)
            .header("Cache-Control", equalTo("no-store"))
            .body(isEmptyString());
    }

    @Test
    void shouldUsePersistedRoleInsteadOfTokenGroups() {
        Account artist = createAccount("artist@example.com", AccountRole.ARTIST);

        given().auth().oauth2(token(artist.getId().toString(), "CUSTOMER"))
            .when().get(PATH)
            .then().statusCode(204);
    }

    @Test
    void shouldDenyCustomerEvenWhenTokenClaimsArtistRole() {
        Account customer = createAccount("customer@example.com", AccountRole.CUSTOMER);

        assertForbidden(token(customer.getId().toString(), "ARTIST"));
    }

    @Test
    void shouldDenyArtistDisabledAfterTokenWasIssued() {
        Account artist = createAccount("artist@example.com", AccountRole.ARTIST);
        String token = login(artist.getEmail());
        QuarkusTransaction.requiringNew().run(() ->
            entityManager.createNativeQuery("UPDATE user_accounts SET status = 'DISABLED' WHERE id = :id")
                .setParameter("id", artist.getId())
                .executeUpdate());

        assertForbidden(token);
    }

    @Test
    void shouldDenyMissingAccountAndInvalidSubject() {
        assertForbidden(token(UUID.randomUUID().toString(), "ARTIST"));
        assertForbidden(token("not-a-uuid", "ARTIST"));
    }

    @Test
    void shouldRejectMissingInvalidExpiredAndWrongIssuerTokens() {
        given().when().get(PATH).then().statusCode(401);
        given().auth().oauth2("invalid").when().get(PATH).then().statusCode(401);

        String expired = Jwt.issuer("users").subject(UUID.randomUUID().toString())
            .groups("ARTIST").expiresAt(Instant.now().minusSeconds(5)).sign();
        String wrongIssuer = Jwt.issuer("other-service").subject(UUID.randomUUID().toString())
            .groups("ARTIST").sign();
        String valid = token(UUID.randomUUID().toString(), "ARTIST");
        int signatureStart = valid.lastIndexOf('.') + 1;
        String tampered = valid.substring(0, signatureStart)
            + (valid.charAt(signatureStart) == 'A' ? 'B' : 'A')
            + valid.substring(signatureStart + 1);

        given().auth().oauth2(expired).when().get(PATH).then().statusCode(401);
        given().auth().oauth2(wrongIssuer).when().get(PATH).then().statusCode(401);
        given().auth().oauth2(tampered).when().get(PATH).then().statusCode(401);
    }

    private Account createAccount(String email, AccountRole role) {
        Account account = new Account(email, PASSWORD_HASH, role);
        QuarkusTransaction.requiringNew().run(() -> accounts.persist(account));
        return account;
    }

    private static String token(String subject, String group) {
        return Jwt.issuer("users").subject(subject).groups(group).sign();
    }

    private static String login(String email) {
        return given().contentType(JSON)
            .body("{\"email\":\"%s\",\"password\":\"a-plaintext-password\"}".formatted(email))
            .when().post("/login")
            .then().statusCode(200)
            .extract().path("token");
    }

    private static void assertForbidden(String token) {
        given().auth().oauth2(token)
            .when().get(PATH)
            .then().statusCode(403)
            .header("Cache-Control", equalTo("no-store"))
            .body(isEmptyString());
    }
}
