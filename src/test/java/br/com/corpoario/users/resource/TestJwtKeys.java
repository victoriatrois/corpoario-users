package br.com.corpoario.users.resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

public class TestJwtKeys implements QuarkusTestResourceLifecycleManager {
    private Path directory;

    @Override
    public Map<String, String> start() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keys = generator.generateKeyPair();
            directory = Files.createTempDirectory("users-jwt-test-");
            Path privateKey = directory.resolve("private.pem");
            Path publicKey = directory.resolve("public.pem");
            Files.writeString(privateKey, pem("PRIVATE KEY", keys.getPrivate().getEncoded()));
            Files.writeString(publicKey, pem("PUBLIC KEY", keys.getPublic().getEncoded()));
            return Map.of(
                "smallrye.jwt.sign.key.location", privateKey.toUri().toString(),
                "mp.jwt.verify.publickey.location", publicKey.toUri().toString(),
                "mp.jwt.verify.issuer", "users");
        } catch (Exception exception) {
            throw new IllegalStateException("Could not generate test JWT keys", exception);
        }
    }

    @Override
    public void stop() {
        if (directory != null) {
            try {
                Files.deleteIfExists(directory.resolve("private.pem"));
                Files.deleteIfExists(directory.resolve("public.pem"));
                Files.deleteIfExists(directory);
            } catch (IOException exception) {
                throw new IllegalStateException("Could not remove test JWT keys", exception);
            }
        }
    }

    private static String pem(String type, byte[] encoded) {
        return "-----BEGIN " + type + "-----\n"
            + Base64.getMimeEncoder(64, new byte[] { '\n' }).encodeToString(encoded)
            + "\n-----END " + type + "-----\n";
    }
}
