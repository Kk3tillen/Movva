# Dados reais, falhas de rede e persistência local

Como o Movva busca os dados no Supabase, como trata cada falha de rede e como abre
sem conexão mostrando o último conteúdo salvo no aparelho.

## 1. Dados reais (Supabase)

| Dado | Tabela / RPC | Data source |
|---|---|---|
| Login | RPC `login_user` | `AuthRepositoryImpl` |
| Perfil | view `perfil_publico` | `PerfilRemoteDataSource` |
| Treinos | `treinos` | `TreinoRemoteDataSource` |
| Exercícios | `treino_exercicios` | `TreinoRemoteDataSource` |
| Execuções de treino | `treino_execucoes` | `TreinoRemoteDataSource` |
| Refeições (dietas) | `dietas` (coluna `itens` jsonb) | `DietaRemoteDataSource` |
| Refeição feita | `dietas.ultima_vez_feita` | `DietaRemoteDataSource` |
| Check-ins | `check_ins` | `CheckInRemoteDataSource` |

- O cliente HTTP é o **supabase-kt**, que usa o **Ktor Client** por baixo
  (`ktor-client-okhttp` no Android, `ktor-client-darwin` no iOS).
- Os **DTOs** (`TreinoDto`, `ExercicioDto`, `ExecucaoDto`, `DietaDto`, `CheckInDto`,
  `PerfilDto`, `ItemRefeicaoDto`) ficam **dentro dos arquivos dos data sources**, na camada
  `data`, e cada um tem `toDomain()` / `toDto()` para converter para o modelo do domínio.
- A permissão `android.permission.INTERNET` está em `androidApp/src/main/AndroidManifest.xml`.

## 2. Falhas de rede

### Declaradas no domínio

`core/domain/Falha.kt` define o que o app conhece:

| Falha | Quando | Mensagem |
|---|---|---|
| `SemConexao` | sem internet, DNS, timeout, conexão caiu | "Sem conexão com a internet. Verifique sua rede e tente novamente." |
| `RespostaInvalida(codigoHttp)` | servidor respondeu erro (ex.: 500) ou corpo ilegível | "O servidor não respondeu como esperado. Tente novamente em alguns minutos." |
| `CredenciaisInvalidas` | login com e-mail/senha errados | "E-mail ou senha inválidos" |
| `NaoAutenticado` | sem sessão local | "Sua sessão terminou. Entre novamente." |
| `NaoEncontrado` | treino/refeição inexistente no aparelho | "Treino não encontrado" etc. |
| `Desconhecida` | qualquer outro erro | a tela usa sua própria mensagem padrão |

### Traduzidas no repositório

`core/network/TradutorDeFalhas.kt` (camada `data`) converte as exceções do supabase-kt/Ktor:

- `HttpRequestException`, `HttpRequestTimeoutException`, timeouts de socket, `IOException` → `SemConexao`
- `RestException` / `PostgrestRestException` (resposta HTTP de erro) → `RespostaInvalida(statusCode)`
- `SerializationException` / `SupabaseEncodingException` → `RespostaInvalida`

Os repositórios usam `paraFalha()`, `tentar { }` e `enviarOuDeixarPendente { }`; os ViewModels
mostram `Falha.mensagem` (via `mensagemParaUsuario(padrao)`) e **nunca** `e.message` cru.
Não há mais `println` de diagnóstico (`TREINO_SYNC_ERRO`, `DIETA_SYNC_ERRO`, `CHECKIN_SYNC_ERRO`…).

### Salvar sem conexão

Toda gravação devolve `StatusEnvio`:

- `Enviado`: chegou ao Supabase.
- `Pendente(falha)`: ficou só no aparelho; a tela mostra
  **"Sem conexão: salvo no aparelho, será enviado depois."** (ou "Servidor com problemas: …" no 500).

O dado continua visível: o novo treino/refeição aparece na lista (vem do SQLDelight) e o
detalhe do treino continua aberto como "Feito hoje".

## 3. Persistência local (SQLDelight)

- **Grava no aparelho primeiro** com `sincronizado = 0`, depois tenta enviar e marca `sincronizado = 1`.
- **Reenvio com upsert, sem duplicar**: `treinos`, `treino_exercicios` e `dietas` por `id`,
  `treino_execucoes` por `treino_id,data`, `check_ins` por `usuario_id,data,grupo_id`.
  Se o envio chegou ao servidor mas o aparelho não marcou como sincronizado, o próximo
  reenvio só sobrescreve a mesma linha.
- **A falha nos exercícios não bloqueia os treinos**: exercícios e execuções sobem em
  etapas separadas; se falharem, ficam pendentes e a lista de treinos sincroniza normalmente.
- **Sem conexão, as listas mostram o cache** (treinos, refeições, perfil, calendário).
- **Cache desatualizado**: quando a atualização pelo servidor falha e há algo guardado, o
  resultado vem como `Sucesso(desatualizado = true, aviso = …)` e a tela mostra uma faixa
  (`core/ui/AvisoDesatualizado`) com o motivo (sem conexão x servidor com problemas).
- **Sem nada guardado**, a falha vira o estado `Erro` com a mensagem da falha e "Tentar novamente".

### Limitações conhecidas

- **"Feito hoje" e as séries registradas são lidos do aparelho.** O detalhe do treino usa
  `execucaoTreinoEntity`; as execuções só são baixadas de `treino_execucoes` quando a lista de
  Treinos sincroniza. Em outro aparelho, elas aparecem depois de abrir a aba Treinos com conexão.
- **Refeições feitas: o servidor guarda só a última data** (`dietas.ultima_vez_feita`). O
  histórico por dia (`refeicaoFeitaEntity`) existe **só no aparelho**. A tabela
  `dieta_refeicoes_feitas` citada em `docs/backend/dieta-itens.md` **não é usada** e não existe no projeto.
  Desmarcar a refeição grava `ultima_vez_feita = null` no servidor.
- **A Home lê só o cache** de treinos e refeições (primeira emissão do repositório); quem
  atualiza pelo servidor são as abas Treinos e Dieta. O calendário da Home sincroniza os check-ins.
- **Sem resolução de conflito**: o último upsert vence.
- **Sessão só local**: o login usa a RPC `login_user` e não autentica no Supabase Auth, então
  `auth.uid()` é `NULL`. As políticas de RLS precisam permitir o acesso com a anon key
  (ver `docs/backend/check-in.md`). Como `treinos` agora usa **upsert**, a tabela precisa
  permitir também `update`, não só `insert`.

## 4. Como verificar

### Testes automatizados (`./gradlew :shared:testAndroidHostTest`)

- `rede/FalhasDeRedeTest`: cada falha com dublês dos data sources (sem conexão x resposta
  inválida em treinos, exercícios, dietas, check-in), salvar offline, upsert sem duplicar,
  exercício falhando sem bloquear o treino.
- `rede/SupabaseRespostaHttpTest`: data source **real** (supabase-kt) com `MockEngine` do Ktor:
  resposta **500** → `RespostaInvalida(500)`; rede caída → `SemConexao`; mensagens diferentes,
  sem crash; abre sem rede com o último conteúdo e o aviso.
- `TreinoRepositoryTest`, `DietaRepositoryTest`, `PerfilRepositoryTest`: com conexão guarda,
  sem conexão devolve o cache (marcado como desatualizado), sem nada guardado dá erro.
- `AvisosDeRedeViewModelTest` e `ViewModelsTurbineTest`: as telas recebem o aviso de cache, o
  "salvo no aparelho" e as mensagens de login (credenciais, sem conexão, 500).

### Teste manual

1. Abra o app com internet, entre e passe pelas abas Treinos, Dieta e Perfil.
2. Feche o app, ligue o **modo avião** e abra de novo: as listas mostram o último conteúdo
   com a faixa "Sem conexão. Mostrando os dados salvos no aparelho…".
3. Ainda offline, crie um treino: volta para a lista com o treino novo e o aviso
   "Sem conexão: salvo no aparelho, será enviado depois."
4. Desligue o modo avião e abra a aba Treinos: o pendente sobe sem duplicar.
5. **Resposta 500**: com um proxy (Charles/mitmproxy/Proxyman) aplique um *rewrite* do status
   das chamadas a `*.supabase.co/rest/v1/*` para 500. A mensagem passa a ser
   "O servidor está com problemas…" / "O servidor não respondeu como esperado…", diferente da
   de sem conexão, e o app não fecha.

### Conferir o Supabase (SQL Editor)

```sql
-- tabelas usadas pelo app
select table_name from information_schema.tables
where table_schema = 'public'
order by table_name;

-- coluna itens em dietas
select column_name, data_type from information_schema.columns
where table_schema = 'public' and table_name = 'dietas';

-- RLS e políticas
select relname, relrowsecurity from pg_class
where relname in ('treinos', 'dietas', 'check_ins', 'treino_exercicios', 'treino_execucoes');

select tablename, policyname, cmd, qual, with_check from pg_policies
where schemaname = 'public'
order by tablename, cmd;
```
