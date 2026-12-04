package br.com.corpoario.users.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;

import br.com.corpoario.users.entity.Account;
import br.com.corpoario.users.entity.AccountRole;
import br.com.corpoario.users.exception.ArtistSetupClosedException;
import br.com.corpoario.users.exception.EmailAlreadyRegisteredException;
import br.com.corpoario.users.exception.InvalidSetupTokenException;
import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.elytron.security.common.BcryptUtil;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.hibernate.exception.ConstraintViolationException;

@ApplicationScoped
public class ArtistSetupService {
    private static final int BCRYPT_COST = 12;
    private static final String EMAIL_UNIQUE_CONSTRAINT = "uk_user_accounts_email";
    private static final String SINGLE_ARTIST_CONSTRAINT = "uk_user_accounts_single_artist";

    @Inject
    AccountRepository repository;

    @ConfigProperty(name = "artist.setup-token")
    Optional<String> setupToken;

    @Transactional
    public Account setUp(String token, String email, String password) {
        if (setupToken.isEmpty() || repository.count("role", AccountRole.ARTIST) > 0) {
            throw new ArtistSetupClosedException();
        }

        if (!tokenMatches(token)) {
            throw new InvalidSetupTokenException();
        }

        Account account = new Account(email, BcryptUtil.bcryptHash(password, BCRYPT_COST), AccountRole.ARTIST);

        try {
            repository.persistAndFlush(account);
        } catch (ConstraintViolationException exception) {
            if (SINGLE_ARTIST_CONSTRAINT.equalsIgnoreCase(exception.getConstraintName())) {
                throw new ArtistSetupClosedException();
            }
            if (EMAIL_UNIQUE_CONSTRAINT.equalsIgnoreCase(exception.getConstraintName())) {
                throw new EmailAlreadyRegisteredException();
            }
            throw exception;
        }

        return account;
    }

    private boolean tokenMatches(String provided) {
        return MessageDigest.isEqual(sha256(provided), sha256(setupToken.orElseThrow()));
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
