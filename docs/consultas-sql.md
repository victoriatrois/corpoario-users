# Consultas SQL de Users

[English](sql-queries.md)

Estas consultas usam a tabela `user_accounts` do PostgreSQL. Os exemplos são
para diagnóstico e administração; evite compartilhar os resultados, pois
podem conter dados pessoais. Nenhuma consulta precisa do campo `password_hash`.

## Conectar ao banco de desenvolvimento

Com o serviço `db` iniciado pelo Docker Compose, execute na raiz do projeto:

```bash
docker compose exec db psql -U users -d users
```

Os comandos abaixo são executados dentro do `psql`. Para sair, use `\q`.
Em outros ambientes, conecte-se ao banco de Users com as credenciais e as
permissões apropriadas; não use os dados de produção em exemplos compartilhados.

## Consultas

### Listar contas recentes

```sql
SELECT id, email, role, status, created_at, updated_at
FROM user_accounts
ORDER BY created_at DESC
LIMIT 50;
```

### Localizar uma conta por e-mail

Altere o valor de `email` antes de executar. A busca normaliza espaços nas
extremidades e letras maiúsculas, como no cadastro.

```sql
\set email 'artist@example.com'

SELECT id, email, role, status, created_at, updated_at
FROM user_accounts
WHERE email = lower(btrim(:'email'));
```

### Verificar a conta da artista

```sql
SELECT id, email, status, created_at, updated_at
FROM user_accounts
WHERE role = 'ARTIST';
```

Uma conta pode publicar quando existe, tem o papel `ARTIST` e está `ACTIVE`.
Para decisões de autorização, o Catálogo deve usar o endpoint documentado no
[README](../README.pt-br.md#autorização-da-artista-para-o-catálogo), não acesso
direto ao banco.

### Contar contas por papel e status

```sql
SELECT role, status, count(*) AS total
FROM user_accounts
GROUP BY role, status
ORDER BY role, status;
```

## Alterações de status

Alterações diretas no banco ignoram as regras e possíveis auditorias da
aplicação. Use-as apenas com autorização, preferencialmente em desenvolvimento,
e confira o ID e o estado atual antes de executar. Em produção, siga os
procedimentos operacionais e de backup do ambiente.

No `psql`, substitua o valor abaixo pelo ID confirmado da conta:

```sql
\set account_id '00000000-0000-0000-0000-000000000000'

SELECT id, email, role, status, updated_at
FROM user_accounts
WHERE id = :'account_id'::uuid;
```

### Desativar uma conta

```sql
UPDATE user_accounts
SET status = 'DISABLED', updated_at = CURRENT_TIMESTAMP
WHERE id = :'account_id'::uuid AND status <> 'DISABLED'
RETURNING id, role, status, updated_at;
```

### Reativar uma conta

```sql
UPDATE user_accounts
SET status = 'ACTIVE', updated_at = CURRENT_TIMESTAMP
WHERE id = :'account_id'::uuid AND status <> 'ACTIVE'
RETURNING id, role, status, updated_at;
```

Se nenhuma linha for retornada, o ID não existe ou a conta já está no estado
solicitado. Após uma mudança, a verificação de autorização consulta o status
atual no banco, inclusive para tokens emitidos anteriormente.
