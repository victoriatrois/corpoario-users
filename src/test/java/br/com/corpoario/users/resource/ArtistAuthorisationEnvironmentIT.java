package br.com.corpoario.users.resource;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.common.DevServicesContext;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.quarkus.test.junit.QuarkusIntegrationTest;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.hamcrest.Matchers.equalTo;

@QuarkusIntegrationTest
@QuarkusTestResource(value = ArtistAuthorisationEnvironmentIT.DisposableDatabase.class, restrictToAnnotatedClass = true)
class ArtistAuthorisationEnvironmentIT {
    @Test
    void shouldAuthoriseArtistWithKeysConfiguredThroughEnvironment() {
        given()
            .contentType(JSON)
            .body("""
                {"token":"test-only-setup-token","email":"artist@example.com","password":"integration-test-password"}
                """)
            .when().post("/admin/artist-setup")
            .then().statusCode(201)
            .body("role", equalTo("ARTIST"));

        String token = given()
            .contentType(JSON)
            .body("""
                {"email":"artist@example.com","password":"integration-test-password"}
                """)
            .when().post("/login")
            .then().statusCode(200)
            .extract().path("token");

        given()
            .auth().oauth2(token)
            .when().get("/internal/artist-authorisation")
            .then().statusCode(204);
    }

    public static class DisposableDatabase implements QuarkusTestResourceLifecycleManager, DevServicesContext.ContextAware {
        private Map<String, String> properties;

        @Override
        public void setIntegrationTestContext(DevServicesContext context) {
            properties = context.devServicesProperties();
        }

        @Override
        public Map<String, String> start() {
            if (properties == null || !properties.containsKey("quarkus.datasource.jdbc.url")
                || !properties.containsKey("quarkus.datasource.username")
                || !properties.containsKey("quarkus.datasource.password")) {
                throw new IllegalStateException("The integration test requires a Dev Services database");
            }
            return Map.of(
                "quarkus.datasource.jdbc.url", properties.get("quarkus.datasource.jdbc.url"),
                "quarkus.datasource.username", properties.get("quarkus.datasource.username"),
                "quarkus.datasource.password", properties.get("quarkus.datasource.password"));
        }

        @Override
        public void stop() {
        }
    }
}
