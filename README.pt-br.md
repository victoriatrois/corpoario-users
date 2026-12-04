# Users

Microsserviço de usuários da plataforma Corpoário, estruturado com Java 25 e
Quarkus.

## Requisitos

- JDK 25
- Maven 3.9 ou superior
- Docker com Docker Compose

## Executar em desenvolvimento

Crie um arquivo `.env` na raiz do projeto com uma senha local do PostgreSQL:

```dotenv
DB_PASSWORD=uma-senha-local
```

Primeiro configure `JWT_PRIVATE_KEY_LOCATION` conforme descrito em
[Login e chave de assinatura JWT](#login-e-chave-de-assinatura-jwt). Carregue
as variáveis do banco no terminal e inicie o banco e a aplicação:

```bash
set -a
. ./.env
set +a

docker compose up -d
mvn quarkus:dev
```

O PostgreSQL de desenvolvimento usa a porta 5434 para não conflitar com o
catálogo. Se o container já existir, execute `docker-compose up -d` novamente
para recriá-lo com a nova porta. O volume mantém os dados e a senha inicial;
alterar `DB_PASSWORD` no `.env` não altera a senha de um banco já inicializado.

Para parar o banco sem apagar os dados, execute `docker-compose down`.
A geração de esquema pelo Hibernate está desabilitada; o Flyway executa as
migrações na inicialização.

Os valores padrão de `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` valem apenas no
modo de desenvolvimento. Em produção, as três variáveis devem ser informadas; a
aplicação não inicia sem elas.

O servidor de desenvolvimento escuta em `127.0.0.1`, acessível apenas no
mesmo computador. Nesse modo, a interface Swagger UI fica disponível em
`http://localhost:8081/q/swagger-ui`. Os endpoints de health check e métricas
Prometheus ficam em `/q/health` e `/q/metrics`.

## Cadastro de clientes

`POST /customers` cria uma conta de cliente a partir de um corpo JSON com
`email` e `password`:

```json
{"email": "client@example.com", "password": "pelo-menos-8-caracteres"}
```

O email é aparado (trim) e convertido para minúsculas antes da validação e da
persistência, e deve ter um domínio com ponto. A senha deve ter pelo menos 8
caracteres e no máximo 72 bytes em UTF-8 (o BCrypt ignora o que passar disso),
e é armazenada apenas como hash BCrypt. O servidor sempre atribui o papel
`CUSTOMER`; `role`, `status` ou qualquer outro campo extra no payload é
ignorado. A resposta nunca inclui a senha nem o seu hash.

| Status | Significado |
| --- | --- |
| `201 Created` | Conta criada; o corpo tem `id`, `email`, `role`, `status` e `createdAt`. |
| `400 Bad Request` | Corpo ausente, JSON malformado, ou email ou senha inválidos. |
| `409 Conflict` | Já existe uma conta com este email, ignorando maiúsculas e espaços nas extremidades. |

Os erros usam o corpo `{"status": 409, "error": "...", "message": "..."}`.

## Login e chave de assinatura JWT

Antes de iniciar a aplicação, configure uma chave privada RSA para assinar os
tokens. Para uma demonstração local, gere o par de chaves uma única vez (não
substitua uma chave existente, pois isso invalida os tokens já emitidos):

```bash
mkdir -p .certs
umask 077
if [ ! -e .certs/users-private.pem ]; then
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out .certs/users-private.pem
fi
openssl pkey -in .certs/users-private.pem -pubout -out .certs/users-public.pem
export JWT_PRIVATE_KEY_LOCATION="file://$PWD/.certs/users-private.pem"
```

`.certs/` é ignorado pelo Git. Nunca versione nem compartilhe a chave privada.
Em ambientes implantados, forneça a chave privada por um secret protegido ou
arquivo montado e configure `JWT_PRIVATE_KEY_LOCATION` com sua localização.
Forneça a chave pública aos serviços consumidores e configure-os para validar
a assinatura, o emissor `users` e a expiração. Proteja o login com TLS e aplique
limitação de requisições antes de expô-lo fora do ambiente local.

`POST /login` aceita `{"email": "client@example.com", "password": "..."}`.
O email é normalizado como no cadastro. Em caso de sucesso, a resposta é
`200 OK` com `{"token": "..."}`; o token assinado contém o ID da conta em
`sub`, seu papel em `groups` e expira após uma hora. Credenciais inválidas ou
conta desabilitada retornam a mesma resposta `401`, sem token. Entrada inválida
ou malformada retorna `400`. Senhas com mais de 72 bytes UTF-8 são rejeitadas
para evitar o truncamento do BCrypt.

## Configuração da conta da artista

A conta da artista nunca é criada pelo cadastro público. Ela é provisionada uma
única vez por `POST /admin/artist-setup`, autorizado por um token de setup
secreto. Antes de iniciar a aplicação, gere um token e
informe-o por variável de ambiente (nunca o versione):

```bash
export ARTIST_SETUP_TOKEN="$(openssl rand -base64 32)"
```

Depois, com o token, envie as credenciais da artista:

```json
{"token": "<ARTIST_SETUP_TOKEN>", "email": "artist@example.com", "password": "pelo-menos-8-caracteres"}
```

Email e senha seguem as mesmas regras do cadastro de clientes, e a senha é
armazenada apenas como hash BCrypt. O token de setup é comparado em tempo
constante; não o registre em logs nem o inclua em requisições compartilhadas.
Depois de criar a conta, pare a aplicação, remova `ARTIST_SETUP_TOKEN` e
reinicie-a. O banco também permite no máximo uma conta `ARTIST`, então o setup
permanece fechado enquanto essa conta existir.

| Status | Significado |
| --- | --- |
| `201 Created` | Conta da artista criada; o corpo tem `id`, `email`, `role`, `status` e `createdAt`. |
| `400 Bad Request` | Corpo ausente, JSON malformado, ou token, email ou senha inválidos. |
| `401 Unauthorized` | O token de setup está errado. |
| `404 Not Found` | O setup está fechado: não há `ARTIST_SETUP_TOKEN` configurado, ou já existe uma conta de artista. A resposta é a mesma nos dois casos e não verifica o token. |
| `409 Conflict` | Já existe uma conta com este email. Ela nunca é promovida a `ARTIST`. |

A restrição a localhost vale apenas no modo de desenvolvimento e não protege
contra outros usuários ou processos no mesmo computador. Antes de habilitar o
setup em um ambiente implantado, restrinja o acesso ao operador, use TLS e
aplique limitação de requisições; verifique esses controles no ambiente. Mantenha
`ARTIST_SETUP_TOKEN` ausente até que eles estejam em funcionamento.

## Executar os testes

```bash
mvn test
```

Os testes usam um container PostgreSQL descartável, iniciado automaticamente
pelo Quarkus Dev Services; por isso, o Docker precisa estar em execução. Eles
nunca usam o banco de desenvolvimento nem `DB_URL`. Se o socket do Docker não
estiver no local padrão, configure-o antes de executar os testes. Para o
perfil padrão do Colima:

```bash
export DOCKER_HOST="unix://${HOME}/.colima/default/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

Exporte essas variáveis no mesmo terminal antes de `mvn quarkus:dev` para os
testes contínuos também encontrarem o Docker. Para outro perfil ou runtime,
use o endpoint informado por `docker context inspect`.
