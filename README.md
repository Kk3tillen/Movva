# Movva

> Treino e dieta, todo dia.

O **Movva** é um aplicativo registrador de **treinos e dietas** que incentiva a constância por meio de gamificação (a "fogueirinha", um contador de dias seguidos). Projeto da disciplina **DIM0524 – Desenvolvimento de Dispositivos Móveis**, feito com Kotlin Multiplatform para Android e iOS.

## Sobre o projeto

**Problema.** Quem treina e faz dieta costuma acompanhar o progresso em apps separados e acaba desistindo por falta de constância.

**Público-alvo.** Pessoas que treinam e/ou fazem dieta e querem acompanhar a rotina de forma unificada.

**Proposta de valor.** Reunir o acompanhamento de treino e de alimentação em um único lugar. Diferente de apps focados só em exercício físico, como o Hevy, o Movva une as duas frentes. A hipótese é que a streak visual cria um incentivo simples e imediato para não quebrar a sequência.

A proposta completa está em [`docs/sprint-0/proposta.md`](docs/sprint-0/proposta.md).

## Links rápidos

- 📦 **APK de debug:** [última release](https://github.com/Kk3tillen/Movva/releases/latest) (arquivo `movva-debug.apk`)
- 🎥 **Vídeos:** [Sprint 0](docs/sprint-0/video.md) · [Sprint 1](docs/sprint-1/video.md)
- 🏗️ **Arquitetura:** [`docs/arquitetura.md`](docs/arquitetura.md)
- 🌐 **Rede e persistência:** [`docs/rede-e-persistencia.md`](docs/rede-e-persistencia.md)
- 🗄️ **Backend (SQL do Supabase):** [`docs/backend/`](docs/backend)

## Funcionalidades

| Funcionalidade | Status |
|---|---|
| Login por e-mail e senha | ✅ |
| Perfil com nome e ID (`user_tag`) copiável | ✅ |
| Cadastro, listagem e detalhe de treinos, com exercícios e séries | ✅ |
| Cadastro de refeições com alimentos do catálogo e marcação "feita hoje" | ✅ |
| Home com resumo do dia, ações rápidas e calendário do mês | ✅ |
| Check-in diário e streak (contador de dias seguidos) | ✅ |
| Funciona sem internet com o último conteúdo salvo | ✅ |
| Tema claro/escuro e responsividade | ✅ |
| Testes de ViewModel, repositório e interface no CI | ✅ |
| Desafio em grupo com amigos (aba Desafios) | 🔜 futuro |

**Fora do escopo do MVP:** desafio em grupo, cadastro de conta pelo app, login social, recuperação de senha, ranking social e painel web.

## Tecnologias

- **Kotlin Multiplatform** e **Compose Multiplatform**, com Material 3, para compartilhar a UI entre Android e iOS
- **Supabase** (Postgres, PostgREST e RPC) como backend, acessado com `supabase-kt`, que usa o **Ktor Client**
- **SQLDelight** para o cache local
- **Koin** para injeção de dependências
- **kotlinx.serialization** e **kotlinx.coroutines** (`StateFlow`)
- **Turbine**, **Robolectric** e **Compose UI Test** nos testes
- **GitHub Actions** para integração contínua

## Como executar (≈ 15 minutos)

### 1. Pré-requisitos

- **Android Studio** (versão recente, compatível com o AGP 9) com **JDK 17** e Android SDK 36
- Um aparelho Android (Android 7.0+, API 24) ou um emulador
- Git
- Xcode, só para rodar o iOS (precisa de Mac)
- Acesso a um projeto Supabase: o da equipe ou um seu (veja [Backend](#backend-supabase))

> Só quer usar o app? Baixe o `movva-debug.apk` da [última release](https://github.com/Kk3tillen/Movva/releases/latest), instale no Android (permita "fontes desconhecidas") e entre com a conta de teste da equipe.

### 2. Clonar

```bash
git clone https://github.com/Kk3tillen/Movva.git
cd Movva
```

### 3. Configurar o `local.properties`

Crie (ou edite) o arquivo `local.properties` na raiz do projeto. O Android Studio já cria esse arquivo com o `sdk.dir`; acrescente as duas linhas do Supabase:

```properties
sdk.dir=/caminho/para/Android/Sdk
supabase.url=https://SEU-PROJETO.supabase.co
supabase.anonKey=SUA_CHAVE_PUBLICA
```

- Os valores ficam em **Supabase → Project Settings → API** (`Project URL` e a chave `anon` / `publishable`). Peça os da equipe ou use os do seu projeto.
- Sem essas linhas, o build do módulo `shared` falha na task `generateSupabaseConfig`.
- O `local.properties` **não é versionado**. No CI, os valores vêm dos secrets `SUPABASE_URL` e `SUPABASE_ANON_KEY`.

### 4. Rodar o app no Android

Pelo Android Studio: abra a pasta do projeto, espere o Gradle sincronizar, escolha a configuração **androidApp** e clique em ▶️.

Pelo terminal:

```bash
./gradlew :androidApp:installDebug         # instala no aparelho/emulador conectado
./gradlew :androidApp:assembleDebug        # só gera o APK em androidApp/build/outputs/apk/debug/
```

No Windows, use `.\gradlew.bat` no lugar de `./gradlew`.

Entre com um usuário existente na tabela `user`. Não há tela de cadastro (veja [como criar um usuário de teste](docs/backend/schema-base.md#criar-um-usuário-de-teste)).

> Se o app fechar com um erro do tipo `no such table`, o banco local do aparelho é de uma versão antiga. Desinstale o app e instale de novo.

### 5. Rodar os testes

```bash
./gradlew :shared:testAndroidHostTest
```

Roda os testes de domínio, repositório, ViewModel (Turbine), falhas de rede (com `MockEngine` do Ktor) e de interface (Compose + Robolectric), sem emulador. É o mesmo comando do CI (`.github/workflows/tests.yml`). O relatório fica em `shared/build/reports/tests/`.

### 6. iOS (opcional)

- **Com Mac:** abra a pasta [`iosApp`](iosApp) no Xcode e execute por lá.
- **Sem Mac:** rode o workflow manual **iOS device IPA (personal sideload)** na aba *Actions*, baixe o artefato `.ipa` e instale no iPhone com uma ferramenta de sideload, como o Sideloadly.

Sem Android Studio, o guia [`docs/build-apk-codespaces.md`](docs/build-apk-codespaces.md) gera o APK num GitHub Codespace.

## Backend (Supabase)

Não há migrations automáticas: o SQL é rodado à mão no **SQL Editor** do Supabase, nesta ordem:

1. [`schema-base.md`](docs/backend/schema-base.md): tabelas `user`, `treinos` e `dietas`, trigger do `user_tag`, RLS, RPC `login_user` e view `perfil_publico`
2. [`exercicios.md`](docs/backend/exercicios.md): `treino_exercicios` e `treino_execucoes`
3. [`check-in.md`](docs/backend/check-in.md): `check_ins`
4. [`dieta-itens.md`](docs/backend/dieta-itens.md): colunas `itens` e `ultima_vez_feita` em `dietas`

## Estrutura do código

O código compartilhado fica no módulo `shared`, em três camadas: **UI** (telas Compose e ViewModels com `StateFlow`), **Domínio** (modelos, regras e interfaces de repositório) e **Dados** (repositórios, data sources remotos com DTOs e cache SQLDelight). O caminho do dado é Supabase → data source → repositório → cache → ViewModel → `StateFlow` → tela; o diagrama está em [`docs/arquitetura.md`](docs/arquitetura.md).

```
Movva/
├── androidApp/                 # ponto de entrada Android
├── iosApp/                     # ponto de entrada iOS (Xcode)
├── shared/src/
│   ├── commonMain/kotlin/br/com/movva/
│   │   ├── components/         # perfil, treino, dieta
│   │   ├── feature/            # checkin, home
│   │   ├── auth/               # login e sessão
│   │   └── core/               # tema, navegação, rede, falhas, banco, componentes de UI
│   ├── commonMain/sqldelight/  # schema do cache local (*.sq)
│   ├── commonTest/             # testes de domínio, repositório, ViewModel e rede
│   └── androidHostTest/        # testes de UI (Robolectric) e do Koin
├── docs/                       # arquitetura, backend, rede, sprints
└── .github/workflows/          # CI (testes e iOS)
```

Cada pacote tem `data`, `domain`, `ui` e `di`.

- **`components/`** (`perfil`, `treino`, `dieta`): os domínios base do produto, usados por mais de uma tela. `TreinoRepository` e `DietaRepository` servem às próprias abas, à Home e ao check-in.
- **`feature/`** (`checkin`, `home`): fluxos que combinam os domínios. `home` não tem camada `data`: só orquestra os repositórios de `checkin`, `treino`, `dieta` e `auth`.

### Home e check-in

- A **Home** mostra o resumo do dia, a streak, ações rápidas (novo treino, registrar refeição) e o calendário do mês com os dias de treino e de dieta.
- O **check-in** do dia é automático. Concluir um treino ("Feito hoje" no detalhe) marca `treino_feito`, e marcar uma refeição como feita marca `dieta_seguida`. Os check-ins vão para a tabela `check_ins`, com upsert por `usuario_id, data, grupo_id`.
- A **streak** conta os dias seguidos com check-in (`feature/checkin/domain`).

### Catálogo local de alimentos (TACO)

Os alimentos da tela "Registrar refeição" vêm de um catálogo fixo no app, [`CatalogoAlimentos.kt`](shared/src/commonMain/kotlin/br/com/movva/components/dieta/domain/CatalogoAlimentos.kt), com 49 alimentos comuns. Os valores por 100 g (kcal, proteína, carboidrato e gordura) são aproximados da **Tabela TACO** (UNICAMP, 4ª ed.). Os itens que não existem na TACO (como salmão e whey) usam médias de referência (USDA ou rótulos). Não há tabela de alimentos no Supabase; os itens escolhidos vão para a coluna `dietas.itens`.

### Sem internet

O app grava tudo primeiro no aparelho (SQLDelight) e envia ao Supabase depois, com upsert, sem duplicar. Sem conexão, as listas mostram o último conteúdo salvo, com uma faixa avisando que podem estar desatualizadas. Ao salvar offline, o app avisa: "salvo no aparelho, será enviado depois". Rede caída e erro do servidor (500) têm mensagens diferentes. Detalhes em [`docs/rede-e-persistencia.md`](docs/rede-e-persistencia.md).

## Limitações

- **Sem cadastro pelo app:** os usuários são criados direto no Supabase.
- **Login fora do Supabase Auth:** a RPC `login_user` valida a senha e a sessão fica só no aparelho. Por isso o RLS libera as tabelas para a anon key, e o filtro por usuário é feito no app. Veja [`schema-base.md`](docs/backend/schema-base.md#5-ajustes-de-rls).
- **"Feito hoje" e as séries** são lidos do aparelho. As execuções de outro aparelho só aparecem depois de abrir a aba Treinos com internet.
- **Refeições feitas:** o servidor guarda só a última data (`dietas.ultima_vez_feita`); o histórico por dia fica no aparelho.
- **A Home lê o cache:** quem atualiza pelo servidor são as abas Treinos e Dieta.
- **Sem resolução de conflito:** se dois aparelhos editam o mesmo item, vence o último envio.
- **Sem migrations no banco local:** depois de atualizar o app, pode ser preciso desinstalar e instalar de novo.
- **Catálogo de alimentos fixo** e com valores aproximados.
- **Aba Desafios** é só um espaço reservado.

## Equipe

| Nome | Papel |
|---|---|
| Déborah Kelly Macedo de Sousa | Desenvolvedora |
| Bruna Lucena da Costa Souto | Desenvolvedora |
| Kezia Ketillen Santos Lima | Desenvolvedora |
