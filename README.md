# Users

[Português (Brasil)](README.pt-br.md)

The Users microservice for the Corpoário digital atelier platform, built
with Java 25 and Quarkus.

## Requirements

- JDK 25
- Maven 3.9 or later
- Docker with Docker Compose

## Run in development mode

Create a `.env` file in the project root with a local PostgreSQL password:

```dotenv
DB_PASSWORD=local-password
```

First configure `JWT_PRIVATE_KEY_LOCATION` and `JWT_PUBLIC_KEY_LOCATION` as
described in [Login and JWT signing key](#login-and-jwt-signing-key). Load the
database variables into your shell, then start the database and application:

```bash
set -a
. ./.env
set +a

docker compose up -d
mvn quarkus:dev
```

The development PostgreSQL uses port 5434 to avoid conflicting with the
catalogue. If the container already exists, run `docker compose up -d` again
to recreate it with the new port. The volume retains its data and initial
password; changing `DB_PASSWORD` in `.env` does not change an initialized
database's password.

To stop the database without deleting its data, run `docker compose down`.
Hibernate schema generation is disabled; Flyway runs migrations at startup.

The defaults for `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` apply to development
mode only. In production, all three must be provided; the application will not
start without them.

The development server binds to `127.0.0.1`, so it is reachable only from the
same computer. In development mode, Swagger UI is available at
`http://localhost:8081/q/swagger-ui`. Health checks and Prometheus metrics are
available at `/q/health` and `/q/metrics`.

For database diagnostics and account status operations, see the
[SQL guide](docs/sql-queries.md).

## Customer registration

`POST /customers` creates a customer account from a JSON body with `email` and
`password`:

```json
{"email": "client@example.com", "password": "at-least-8-characters"}
```

The email is trimmed and lowercased before validation and persistence, and must
have a dotted domain. The password must have at least 8 characters and at most
72 bytes in UTF-8 (BCrypt ignores anything longer), and is stored only as a
BCrypt hash. The server always assigns the `CUSTOMER` role; any `role`, `status`
or other extra field in the payload is ignored. The response never includes the
password or its hash.

| Status | Meaning |
| --- | --- |
| `201 Created` | Account created; the body has `id`, `email`, `role`, `status` and `createdAt`. |
| `400 Bad Request` | Missing body, malformed JSON, or an invalid email or password. |
| `409 Conflict` | An account with this email already exists, ignoring case and surrounding whitespace. |

Errors use the body `{"status": 409, "error": "...", "message": "..."}`.

## Login and JWT signing key

Before starting the application, configure an RSA private key for signing. For
a local demonstration, generate a key pair once (do not replace an existing
key, as doing so invalidates previously issued tokens):

```bash
mkdir -p .certs
umask 077
if [ ! -e .certs/users-private.pem ]; then
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out .certs/users-private.pem
fi
openssl pkey -in .certs/users-private.pem -pubout -out .certs/users-public.pem
export JWT_PRIVATE_KEY_LOCATION="file://$PWD/.certs/users-private.pem"
export JWT_PUBLIC_KEY_LOCATION="file://$PWD/.certs/users-public.pem"
```

`.certs/` is ignored by Git. Never commit or share the private key. In deployed
environments, provide the private key through a protected secret or mounted
file and set `JWT_PRIVATE_KEY_LOCATION` to its location. Set
`JWT_PUBLIC_KEY_LOCATION` to the corresponding public key so Users can verify
its own tokens. Provide the public key to consuming services and configure
them to verify the signature, issuer
`users` and expiration. Protect login traffic with TLS and apply rate limiting
before exposing it outside the local environment.

`POST /login` accepts `{"email": "client@example.com", "password": "..."}`.
The email is normalised as in registration. A successful response is
`200 OK` with `{"token": "..."}`; the signed token has the account ID in
`sub`, its role in `groups` and expires after one hour. Invalid credentials
or a disabled account return the same `401` response without a token.
Malformed or invalid input returns `400`. Passwords over 72 UTF-8 bytes are
rejected to avoid BCrypt truncation.

## Artist authorisation for Catalogue

`GET /internal/artist-authorisation` lets Catalogue check whether the
authenticated account may publish. Forward the user's login JWT in the
`Authorization: Bearer <token>` header; no request body or account ID is
needed. Users verifies the signature, issuer `users` and expiration, then
looks up the token's subject in its database. It checks the current account
status and role rather than trusting the role in the token. Token expiration
is checked without clock skew, so keep service clocks synchronized.

| Status | Meaning |
| --- | --- |
| `204 No Content` | The account exists, is active and has the `ARTIST` role. |
| `401 Unauthorised` | The bearer token is missing, invalid or expired. |
| `403 Forbidden` | The authenticated subject is invalid or does not identify an active `ARTIST` account. |

The `204` and `403` responses have no body and must not be cached. Catalogue
must deny publication if Users cannot be reached or returns any response other
than `204`. Use TLS between services and do not log bearer tokens.

To try this in Postman, select the Local environment, log in with the artist's
credentials using the Login request, and copy the response token into the
secret `userToken` environment variable. Then send Verify artist authorisation.
Do not commit or share the token.

## Artist account setup

The artist account is never created by public registration. It is provisioned
once through `POST /admin/artist-setup`, which is authorised by a secret setup
token. Before starting the application, generate a long random token and provide
it as an environment variable (never commit it):

```bash
export ARTIST_SETUP_TOKEN="$(openssl rand -base64 32)"
```

Then, with the token, send the artist's credentials:

```json
{"token": "<ARTIST_SETUP_TOKEN>", "email": "artist@example.com", "password": "at-least-8-characters"}
```

The email and password follow the same rules as customer registration, and the
password is stored only as a BCrypt hash. The setup token is compared in
constant time; do not log it or include it in requests shared with others.
Once the account is created, stop the application, unset `ARTIST_SETUP_TOKEN`,
and restart it. The database also allows at most one `ARTIST` account, so setup
remains closed while that account exists.

| Status | Meaning |
| --- | --- |
| `201 Created` | Artist account created; the body has `id`, `email`, `role`, `status` and `createdAt`. |
| `400 Bad Request` | Missing body, malformed JSON, or an invalid token, email or password. |
| `401 Unauthorised` | The setup token is wrong. |
| `404 Not Found` | Setup is closed: no `ARTIST_SETUP_TOKEN` is configured, or an artist account already exists. The response is the same in both cases and does not check the token. |
| `409 Conflict` | An account with this email already exists. It is never promoted to `ARTIST`. |

The localhost restriction applies to development mode only and does not protect
against other users or processes on the same computer. Before enabling setup in
any deployed environment, restrict ingress to the operator, use TLS and apply
rate limiting; verify these controls in that environment. Keep
`ARTIST_SETUP_TOKEN` unset until they are in place.

## Run the tests

```bash
mvn test
```

To also smoke-test the packaged application in the production profile with
fresh keys supplied through environment variables, run:

```bash
sh scripts/test-production-authorisation.sh
```

This runs the full test suite and the integration test against a disposable
database. It generates temporary keys and removes them afterwards.

Tests run against a disposable PostgreSQL container started automatically by
Quarkus Dev Services, so Docker must be running. They never use the development
database or `DB_URL`. If the Docker socket is not at the default location,
configure it before running tests. For the default Colima profile:

```bash
export DOCKER_HOST="unix://${HOME}/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

Export these variables in the same terminal before `mvn quarkus:dev` so
continuous tests can also find Docker. For another profile or runtime, use the
endpoint reported by `docker context inspect`.
