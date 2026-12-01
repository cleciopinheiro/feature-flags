# feature-flags

[![CI](https://github.com/cleciopinheiro/feature-flags/actions/workflows/ci.yml/badge.svg)](https://github.com/cleciopinheiro/feature-flags/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/java-25-orange)
![Spring Boot](https://img.shields.io/badge/spring%20boot-4.2-6db33f)
![Angular](https://img.shields.io/badge/angular-22-dd0031)
![License: MIT](https://img.shields.io/badge/license-MIT-green)

**Serviço de feature flags** com **Spring Boot** e painel administrativo em **Angular**: ligue e
desligue funcionalidades por ambiente, libere para um percentual dos usuários ou para públicos
específicos (regras de targeting), sem novo deploy — e com trilha de auditoria de cada mudança.

🇺🇸 [Read in English](README.en.md)

![Lista de flags por ambiente](docs/flags.jpg)

```bash
$ curl -X POST http://localhost:4200/api/v1/flags/new-checkout/evaluate \
    -H "X-API-Key: sdk-prd-…" -H "Content-Type: application/json" \
    -d '{"targetingKey": "user-42", "attributes": {"email": "ana@mybank.com.br"}}'

{"flagKey":"new-checkout","value":true,"reason":"TARGETING_MATCH","ruleIndex":0}
```

## Funcionalidades

- **Flags por ambiente** (development, staging, production), cada uma ligada/desligada de forma
  independente. Toda flag nasce **desligada** em todos os ambientes.
- **Regras de targeting**: `country IN [BR, PT]`, `email ENDS_WITH [@mybank.com.br]`,
  `appVersion STARTS_WITH [2.]`… Quem casa com qualquer regra recebe a funcionalidade.
- **Rollout percentual determinístico** com MurmurHash3: o mesmo usuário sempre cai no mesmo
  bucket, aumentar o percentual só **adiciona** usuários e cada flag tem uma coorte independente.
- **Toda avaliação explica o motivo** (`DISABLED`, `TARGETING_MATCH`, `PERCENTAGE_ROLLOUT`…) e o
  bucket do usuário. Flag inexistente não é erro: retorna `false` (padrão seguro).
- **Trilha de auditoria**: quem mudou o quê, em qual ambiente, com o estado antes e depois. A
  mudança e o registro de auditoria são gravados na **mesma transação**.
- **Lock otimista**: duas pessoas editando a mesma flag não sobrescrevem uma à outra (HTTP 409).
- **Segurança em duas cadeias**: painel/API admin com **JWT** e papéis `ADMIN` / `VIEWER`; SDKs
  com **chave por ambiente** (`X-API-Key`), com rotação de chave.
- **Avaliação sem consulta ao banco**: snapshots por ambiente em cache (Caffeine), invalidados
  **após o commit**.
- **Painel Angular 22** (standalone components, signals, Angular Material): lista com toggles por
  ambiente, editor de regras e rollout, playground "o que o usuário X recebe?", auditoria
  paginada e gestão de chaves.
- **OpenAPI/Swagger**, erros no padrão **RFC 9457 (Problem Details)**, Flyway, Actuator
  (health/readiness), Docker Compose e CI no GitHub Actions.

| Editor de regras e rollout | Playground |
| --- | --- |
| ![Editor](docs/flag-detail.jpg) | ![Playground](docs/playground.jpg) |

## Arquitetura

```mermaid
flowchart LR
    subgraph Clientes
        UI["Painel Angular<br/>(JWT)"]
        APP["Suas aplicações / SDKs<br/>(X-API-Key)"]
    end
    UI -->|/api/admin/**| ADM
    APP -->|/api/v1/**| SDK
    subgraph "Spring Boot"
        ADM[Admin API<br/>flags · ambientes · auditoria] --> SVC[FlagService]
        SVC -->|mesma transação| AUD[AuditService]
        SVC -. "FlagsChangedEvent<br/>(após commit)" .-> CACHE
        SDK[SDK API] --> EVAL[EvaluationService]
        EVAL --> CACHE[("Cache Caffeine<br/>snapshots por ambiente")]
        EVAL --> FE[FlagEvaluator<br/>regras + MurmurHash3]
    end
    SVC --> DB[("PostgreSQL<br/>Flyway · JSONB")]
    AUD --> DB
    CACHE -. "cache miss" .-> DB
```

Ordem de avaliação de uma flag em um ambiente:

1. flag inexistente ou arquivada → `false` (`FLAG_NOT_FOUND`)
2. desligada no ambiente → `false` (`DISABLED`)
3. primeira regra de targeting que casar → `true` (`TARGETING_MATCH`)
4. rollout: 100% → `true`; senão, `bucket(flagKey:targetingKey) < percentual` (`PERCENTAGE_ROLLOUT`)

## Como rodar

Requisito: Docker.

```bash
git clone https://github.com/cleciopinheiro/feature-flags.git
cd feature-flags
docker compose up --build
```

| O quê | Onde |
| --- | --- |
| Painel | http://localhost:4200 (usuários `admin/admin` e `viewer/viewer`) |
| Swagger UI | http://localhost:4200/swagger-ui.html |
| API direto no backend | http://localhost:8080 |
| PostgreSQL | `localhost:5433` (featureflags/featureflags) |

As chaves de SDK de cada ambiente aparecem em **Environments** no painel.

### Desenvolvimento local

```bash
docker compose up -d postgres          # só o banco
cd backend && ./mvnw spring-boot:run   # API em :8080 (Java 25)
cd frontend && npm install && npm start # painel em :4200, com proxy para a API
```

Sem PostgreSQL local? `./mvnw spring-boot:test-run` sobe a API com um PostgreSQL descartável via
Testcontainers.

## API

### Para aplicações (`X-API-Key`)

| Método | Rota | Descrição |
| --- | --- | --- |
| `POST` | `/api/v1/flags/{key}/evaluate` | Avalia uma flag para um contexto |
| `POST` | `/api/v1/evaluate` | Avalia todas as flags ativas (para aquecer o cache do SDK) |

O contexto segue a nomenclatura do [OpenFeature](https://openfeature.dev):
`{"targetingKey": "user-42", "attributes": {"country": "BR", "plan": "premium"}}`.

### Administração (`Authorization: Bearer <jwt>`)

| Método | Rota | Papel |
| --- | --- | --- |
| `POST` | `/api/auth/login` | público |
| `GET` | `/api/admin/flags[?search=&includeArchived=]` | VIEWER |
| `POST` | `/api/admin/flags` | ADMIN |
| `PUT` | `/api/admin/flags/{key}` | ADMIN |
| `PUT` | `/api/admin/flags/{key}/environments/{env}` | ADMIN |
| `POST` | `/api/admin/flags/{key}/archive` · `/restore` | ADMIN |
| `GET` | `/api/admin/environments` | VIEWER (chave mascarada) |
| `POST` | `/api/admin/environments/{env}/rotate-key` | ADMIN |
| `GET` | `/api/admin/audit[?flagKey=&page=&size=]` | VIEWER |
| `POST` | `/api/admin/playground/evaluate` | VIEWER |

Exemplo — liberar o novo checkout em produção para funcionários e 10% dos demais usuários:

```bash
curl -X PUT http://localhost:4200/api/admin/flags/new-checkout/environments/production \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{
        "enabled": true,
        "rolloutPercentage": 10,
        "rules": [{"attribute": "email", "operator": "ENDS_WITH", "values": ["@mybank.com.br"]}],
        "version": 0
      }'
```

`version` é a versão lida; se alguém salvou antes, a resposta é `409 Conflict`.

## Decisões de projeto

- **Avaliação como função pura.** `FlagEvaluator` não tem I/O nem Spring: recebe um snapshot
  imutável e um contexto e sempre devolve a mesma resposta. É trivial de testar e seguro no
  caminho crítico.
- **MurmurHash3 implementado no projeto**, validado contra os vetores de referência. É o mesmo
  algoritmo usado por várias ferramentas de feature flags, então um SDK em outra linguagem
  calcularia o mesmo bucket.
- **`flagKey` faz parte do hash**: sem isso, os mesmos 10% dos usuários receberiam todos os
  experimentos ao mesmo tempo.
- **Cache invalidado após o commit** (`@TransactionalEventListener`). Invalidar dentro da
  transação abriria uma janela em que uma requisição concorrente recarrega o dado antigo e o
  coloca de volta no cache. Um TTL curto limita a defasagem quando há várias instâncias.
- **Auditoria na mesma transação** (`Propagation.MANDATORY`): não existe mudança sem registro,
  nem registro de mudança que não aconteceu.
- **Regras em JSONB**: são sempre lidas e gravadas junto com a configuração, então uma tabela
  separada só adicionaria joins.
- **Duas `SecurityFilterChain`s** independentes: um vazamento de chave de SDK não dá acesso à
  API administrativa, e um JWT administrativo não serve como chave de SDK.
- **Usuários em configuração** para o projeto rodar sozinho. Em produção, o ponto de extensão é
  o resource server OAuth2 do Spring Security (Keycloak, Entra ID, Okta).
- **Padrão seguro**: flag nova nasce desligada; flag inexistente, arquivada ou rollout parcial
  sem `targetingKey` resultam em `false`. Atributo ausente nunca casa uma regra, nem `NOT_IN`.

## Testes

```bash
cd backend && ./mvnw verify    # 39 testes: unitários + integração com PostgreSQL real (Testcontainers)
cd frontend && npm test        # Vitest
```

- `FlagEvaluatorTest`: operadores, ordem de avaliação, distribuição do rollout (30% ± 1% em
  100 mil usuários), estabilidade, monotonicidade e independência entre flags.
- `MurmurHash3Test`: vetores de referência do algoritmo.
- `FeatureFlagsApiIntegrationTest`: ciclo completo via HTTP (criar → configurar → avaliar →
  auditar), conflito de versão, papéis, chaves inválidas, rotação de chave, Problem Details.

## Stack

Java 25 · Spring Boot 4.2 (Web MVC, Data JPA, Security, OAuth2 Resource Server, Validation,
Cache, Actuator) · Hibernate 7 · PostgreSQL 17 · Flyway · Caffeine · springdoc-openapi ·
JUnit 5 · Testcontainers · Angular 22 · Angular Material · RxJS · Vitest · Docker · GitHub Actions

## Próximos passos

- Streaming de mudanças (SSE) para os SDKs atualizarem sem polling
- SDK Java/TypeScript com cache local e compatível com OpenFeature
- Flags com variações além de booleanas (string, número, JSON) e testes A/B
- Segmentos reutilizáveis entre flags
- Aprovação em duas etapas para mudanças em produção

## Licença

[MIT](LICENSE)
