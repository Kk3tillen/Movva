# Schema base do Supabase

As tabelas `user`, `treinos` e `dietas`, o trigger que gera o `user_tag`, a RPC
`login_user` e a view `perfil_publico` foram criados à mão no dashboard, antes dos
outros documentos desta pasta. Este arquivo registra esse schema para que qualquer
pessoa consiga recriar o backend do zero.

Ordem para montar um projeto Supabase novo:

1. este arquivo (`schema-base.md`);
2. [exercicios.md](exercicios.md) (`treino_exercicios`, `treino_execucoes`);
3. [check-in.md](check-in.md) (`check_ins`);
4. [dieta-itens.md](dieta-itens.md) (colunas `itens` e `ultima_vez_feita` em `dietas`).

> **Origem do SQL.** As colunas de `treinos`, `dietas` e `perfil_publico` foram
> conferidas no projeto em produção, por leitura com a anon key, e batem com os DTOs do
> app. A definição exata de `user`, do trigger, da RPC e da view só existe no dashboard.
> As seções marcadas com **⚠️ confirmar** são reconstruídas a partir do que o app usa e
> devem ser substituídas pelo SQL real de quem as criou. A seção 6 traz as consultas que
> extraem esse SQL.

## 1. Tabela `user`

O app nunca lê essa tabela direto: o login passa pela RPC e o perfil pela view.
Com a anon key, um `select` devolve lista vazia, ou seja, o RLS está ligado e não há
política de leitura pública. Isso é o esperado, porque a tabela guarda a senha.

**⚠️ confirmar** (colunas deduzidas da RPC e da view):

```sql
create extension if not exists pgcrypto;

create table if not exists public."user" (
    id         uuid primary key default gen_random_uuid(),
    name       text not null,
    email      text not null unique,
    password   text not null,           -- hash (crypt/bcrypt), nunca texto puro
    user_tag   text unique,              -- preenchido pelo trigger (seção 2)
    created_at timestamptz not null default now()
);

alter table public."user" enable row level security;
-- sem políticas para anon: só a RPC (security definer) e a view acessam a tabela
```

`user` é palavra reservada no Postgres, então o nome precisa ir entre aspas.

## 2. Trigger do `user_tag`

O `user_tag` é o ID público e copiável que aparece no Perfil. Em produção ele tem o
formato `nome_sobrenome`, em minúsculas e separado por `_`.

**⚠️ confirmar** (reconstrução do comportamento):

```sql
create or replace function public.gerar_user_tag()
returns trigger
language plpgsql
as $$
declare
    base text;
    tag  text;
    n    int := 0;
begin
    if new.user_tag is not null then
        return new;
    end if;

    base := lower(regexp_replace(unaccent(trim(new.name)), '[^a-zA-Z0-9]+', '_', 'g'));
    tag := base;
    while exists (select 1 from public."user" where user_tag = tag) loop
        n := n + 1;
        tag := base || '_' || n;
    end loop;

    new.user_tag := tag;
    return new;
end;
$$;

create trigger user_tag_before_insert
    before insert on public."user"
    for each row execute function public.gerar_user_tag();
```

Requer `create extension if not exists unaccent;`.

## 3. Tabela `treinos`

Colunas conferidas em produção (`TreinoDto` em `components/treino/data/TreinoRemoteDataSource.kt`):

```sql
create table if not exists public.treinos (
    id          uuid primary key,          -- gerado no app (UUID), permite upsert
    usuario_id  uuid not null,
    nome        text not null,
    tipo        text not null,
    duracao_min integer not null check (duracao_min > 0),
    data        date not null,
    observacoes text null,
    created_at  timestamptz not null default now()
);

create index if not exists treinos_usuario_data_idx on public.treinos (usuario_id, data desc);
```

## 4. Tabela `dietas`

Colunas conferidas em produção (`DietaDto` em `components/dieta/data/DietaRemoteDataSource.kt`).
`itens` e `ultima_vez_feita` vieram depois, em [dieta-itens.md](dieta-itens.md):

```sql
create table if not exists public.dietas (
    id               uuid primary key,     -- gerado no app (UUID), permite upsert
    usuario_id       uuid not null,
    tipo_refeicao    text not null,        -- "Café da manhã", "Almoço", ...
    descricao        text not null,
    data             date not null,
    itens            jsonb not null default '[]'::jsonb,
    ultima_vez_feita date null,
    created_at       timestamptz not null default now()
);

create index if not exists dietas_usuario_data_idx on public.dietas (usuario_id, data desc);
```

## 5. Ajustes de RLS

O app **não autentica no Supabase Auth**. O login chama a RPC `login_user` e guarda a
sessão só no aparelho (SQLDelight), então toda chamada sai com a anon key e
`auth.uid()` é `NULL`. Uma política `usuario_id = auth.uid()` bloquearia tudo.

Em produção, `treinos`, `dietas`, `check_ins`, `treino_exercicios` e
`treino_execucoes` respondem à leitura com a anon key. A estratégia adotada é liberar
essas tabelas para `anon` e filtrar por `usuario_id` no app:

```sql
alter table public.treinos enable row level security;
alter table public.dietas  enable row level security;

create policy "treinos_anon_all" on public.treinos
    for all to anon using (true) with check (true);

create policy "dietas_anon_all" on public.dietas
    for all to anon using (true) with check (true);
```

- Precisa ser `for all` (ou `select` + `insert` + `update`), porque o app faz **upsert**
  em `treinos` e `dietas`. Só `insert` faz o reenvio de um item pendente falhar.
- Faça o mesmo em `check_ins`, `treino_exercicios` e `treino_execucoes`.
- **Limitação de segurança conhecida:** com a anon key, qualquer cliente lê e escreve
  dados de qualquer `usuario_id`. Corrigir isso exige migrar o login para o Supabase
  Auth (fora do escopo do MVP).

## 6. RPC `login_user` e view `perfil_publico`

**⚠️ confirmar com quem criou.** O contrato que o app usa é este:

| Objeto | Entrada | Saída | Usado em |
|---|---|---|---|
| `rpc/login_user` | `p_email text`, `p_password text` | `setof (id uuid, name text, user_tag text)`; lista vazia quando a senha ou o e-mail estão errados (HTTP 200) | `auth/data/AuthRepositoryImpl.kt` |
| `perfil_publico` | filtro `id = eq.<usuario_id>` | `id uuid`, `name text`, `user_tag text` (sem e-mail nem senha) | `components/perfil/data/PerfilRemoteDataSource.kt` |

Esboço compatível com esse contrato:

```sql
create or replace function public.login_user(p_email text, p_password text)
returns table (id uuid, name text, user_tag text)
language sql
security definer
set search_path = public
as $$
    select u.id, u.name, u.user_tag
    from public."user" u
    where lower(u.email) = lower(p_email)
      and u.password = crypt(p_password, u.password);
$$;

grant execute on function public.login_user(text, text) to anon;

create or replace view public.perfil_publico as
    select id, name, user_tag from public."user";

grant select on public.perfil_publico to anon;
```

### Extrair o SQL real do projeto

Rode no SQL Editor e cole o resultado nas seções acima, no lugar dos esboços:

```sql
-- tabela user
select column_name, data_type, is_nullable, column_default
from information_schema.columns
where table_schema = 'public' and table_name = 'user'
order by ordinal_position;

-- trigger do user_tag e a função que ele chama
select pg_get_triggerdef(t.oid), pg_get_functiondef(t.tgfoid)
from pg_trigger t
where t.tgrelid = 'public."user"'::regclass and not t.tgisinternal;

-- RPC login_user
select pg_get_functiondef('public.login_user'::regproc);

-- view perfil_publico
select pg_get_viewdef('public.perfil_publico'::regclass, true);

-- políticas de RLS
select tablename, policyname, roles, cmd, qual, with_check
from pg_policies where schemaname = 'public'
order by tablename, cmd;
```

### Criar um usuário de teste

Não há tela de cadastro no app. **⚠️ confirmar** (depende da coluna de senha):

```sql
insert into public."user" (name, email, password)
values ('Pessoa Teste', 'teste@movva.app', crypt('senha123', gen_salt('bf')));
```
