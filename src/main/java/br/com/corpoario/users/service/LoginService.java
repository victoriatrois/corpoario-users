package br.com.corpoario.users.service;

import java.time.Duration;
import java.util.Optional;

import br.com.corpoario.users.entity.Account;
import br.com.corpoario.users.entity.AccountStatus;
import br.com.corpoario.users.repository.AccountRepository;

import io.quarkus.elytron.security.common.BcryptUtil;
import io.smallrye.jwt.build.Jwt;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class LoginService {
    private static final String DUMMY_HASH = BcryptUtil.bcryptHash("not-an-account-password", 12);

    @Inject
    AccountRepository accountRepository;

    @Transactional
    public Optional<String> authenticate(String email, String password) {
        Optional<Account> account = accountRepository.findByEmail(email);
        boolean matches = account.isPresent()
            ? account.get().matchesPassword(password)
            : BcryptUtil.matches(password, DUMMY_HASH);

        return account.filter(found -> matches && found.getStatus() == AccountStatus.ACTIVE)
            .map(found -> Jwt.issuer("users")
                .subject(found.getId().toString())
                .groups(found.getRole().name())
                .expiresIn(Duration.ofHours(1))
                .sign());
    }
}
