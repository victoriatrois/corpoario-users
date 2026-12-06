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

Primeiro configure `JWT_PRIVATE_KEY_LOCATION` e `JWT_PUBLIC_KEY_LOCATION`
conforme descrito em [Login e chave de assinatura JWT](#login-e-chave-de-assinatura-jwt).
Carregue as variáveis do banco no terminal e inicie o banco e a aplicação:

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

Para diagnóstico do banco e operações de status de contas, consulte o
[guia de consultas SQL](docs/consultas-sql.md).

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
export JWT_PUBLIC_KEY_LOCATION="file://$PWD/.certs/users-public.pem"
```

`.certs/` é ignorado pelo Git. Nunca versione nem compartilhe a chave privada.
Em ambientes implantados, forneça a chave privada por um secret protegido ou
arquivo montado e configure `JWT_PRIVATE_KEY_LOCATION` com sua localização.
Configure `JWT_PUBLIC_KEY_LOCATION` com a chave pública correspondente para
que Users possa validar seus próprios tokens.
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

## Autorização da artista para o Catálogo

`GET /internal/artist-authorisation` permite ao Catálogo verificar se a conta
autenticada pode publicar. Encaminhe o JWT do login no cabeçalho
`Authorization: Bearer <token>`; não é necessário enviar corpo ou ID de
conta. Users valida a assinatura, o emissor `users` e a expiração, e consulta
o subject do token no banco. A verificação usa o status e o papel atuais da
conta, sem confiar no papel presente no token. A expiração é verificada sem
margem para diferenças de relógio; mantenha os relógios dos serviços
sincronizados.

| Status | Significado |
| --- | --- |
| `204 No Content` | A conta existe, está ativa e tem o papel `ARTIST`. |
| `401 Unauthorised` | O token bearer está ausente, é inválido ou expirou. |
| `403 Forbidden` | O subject autenticado é inválido ou não identifica uma conta `ARTIST` ativa. |

As respostas `204` e `403` não têm corpo e não devem ser armazenadas em cache.
O Catálogo deve negar a publicação se Users estiver indisponível ou retornar
qualquer resposta diferente de `204`. Use TLS entre os serviços e não registre
tokens bearer em logs.

Para testar no Postman, selecione o ambiente Local, entre com as credenciais
da artista usando a requisição Login e copie o token da resposta para a
variável secreta de ambiente `userToken`. Depois, envie a requisição Verify
artist authorisation. Não versione nem compartilhe o token.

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
| `401 Unauthorised` | O token de setup está errado. |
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

Para também executar um teste de fumaça da aplicação empacotada no perfil de
produção, com chaves novas fornecidas por variáveis de ambiente, execute:

```bash
sh scripts/test-production-authorisation.sh
```

O comando executa a suíte completa e o teste de integração em um banco
descartável. As chaves temporárias são geradas e removidas automaticamente.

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
