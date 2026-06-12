---
stepsCompleted: [1, 2, 3, 4, 5, 6, 7, 8]
lastStep: 8
status: complete
completedAt: '2026-05-22'
inputDocuments:
  - separator/ESTRUTURA-BASE.md
  - Especificação Analítica NFS-e Inference Engine (sessão Mary)
workflowType: architecture
project_name: xml-separator
user_name: Bruno.figueira_sankh
date: '2026-05-22'
---

# Architecture Decision Document — xml-separator

_Documento construído colaborativamente. Seções adicionadas conforme decisões arquiteturais são tomadas._

---

## Análise de Contexto do Projeto

### Visão Geral

Extensão do microserviço `xml-separator` com módulo de **Inferência Probabilística NFS-e** — classificação assíncrona de XMLs fiscais de Nota Fiscal de Serviços Eletrônica via motor de score por tags, dado que NFS-e não possui padrão nacional único.

### Requisitos Funcionais

| # | Requisito | Status |
|---|-----------|--------|
| RF-01 a RF-08 | Ingestão SQS, separação S3, classificação fiscal, persistência, status | Existente |
| RF-09 | Inferência probabilística NFS-e assíncrona via scheduler | **NOVO** |
| RF-10 | API REST para catálogo de layouts e limiar de confiança | **NOVO** |

### Requisitos Não-Funcionais

| NFR | Valor | Implicação Arquitetural |
|-----|-------|------------------------|
| Volume | 300–60.000 arquivos/lote | Phase 2 suporta mesma escala; async elimina pressão de latência |
| Precisão | Falso positivo crítico | Limiar 0.65; baixa confiança → `unknown` |
| Atualização catálogo | Sem redeploy | Cache Caffeine + TTL + `@CacheEvict` via endpoint |
| Rastreabilidade | Logs por etapa | Padrão `[NFSE-INFERENCE]` em todos os novos serviços |
| Segurança XML | Mitigação XXE/DTD | Reutiliza `DocumentBuilderFactory` seguro existente |
| Timeout guard | Prefixo em `A` sem progressão | Scheduler detecta e marca `E` automaticamente |

### Escala e Complexidade

- **Domínio:** Backend processing / Event-driven / Cloud Storage
- **Complexidade:** ALTA — pool adaptativo existente + inferência probabilística nova
- **Componentes novos:** 3 services + 2 controllers + 3 entities + 3 repositories + 3 tabelas Flyway

### Restrições Técnicas

- Java 21 + Virtual Threads — scheduler também usa VT
- Spring Boot 3.4.x — `@Scheduled` nativo
- Construtor único explícito obrigatório nos novos serviços (padrão do projeto)
- Testes com instanciação explícita (sem mocks de construtor)
- LocalStack — Phase 2 lê/move arquivos via `S3Service` existente

### Cross-Cutting Concerns

| Concern | Status | Aplicação no Inference Engine |
|---------|--------|-------------------------------|
| Logs estruturados | Existente | Padrão `[NFSE-INFERENCE]` |
| Retry/backoff S3 | Existente | Reutilizado via `S3Service` |
| Segurança XML (XXE) | Existente | Reutilizado via `DocumentBuilderFactory` |
| Normalização encoding | Existente | Reutilizado via `EncodingService` |
| Cache com TTL | **NOVO** | `Caffeine` + `@EnableCaching` + `@CacheEvict` |
| Transações DB | Existente | Novas tabelas seguem padrão JPA |

### Capturas do Party Mode

| # | Decisão | Origem |
|---|---------|--------|
| PM-01 | `XmlClassifierService` remove NFS-e como fallback — XMLs não identificados → `unknown` | Mary + Winston |
| PM-02 | Cache de catálogo usa `Caffeine` + `@EnableCaching`, TTL configurável, `@CacheEvict` via endpoint | Amelia + Winston |
| PM-03 | Timeout guard: `A` sem progressão por X min → `E` automático via scheduler | John + Winston |
| PM-04 | Handoff Phase1→Phase2: `nfse_inference_result` pré-populado com candidatos da run | Amelia + Winston |
| PM-05 | Endpoint catálogo: interno/admin, `@Tag(name="Admin")` OpenAPI, nota de evolução para Spring Security | John + Winston |

---

## Fundação Tecnológica (Projeto Existente)

Projeto já inicializado e em produção. Stack estabelecida:

| Camada | Tecnologia | Versão |
|--------|-----------|--------|
| Linguagem | Java | 21 |
| Framework | Spring Boot | 3.4.x |
| Mensageria | AWS SQS | LocalStack |
| Armazenamento | AWS S3 | LocalStack |
| Banco | PostgreSQL | 16 |
| Build | Maven | — |
| Concorrência | Virtual Threads + pool adaptativo | Java 21 nativo |
| Migrações | Flyway | — |
| Testes | JUnit 5 + Mockito | — |
| **Cache (NOVO)** | **Caffeine** | **Spring Boot Cache** |

Nenhum starter externo necessário — extensão do codebase existente.

---

## Decisões Arquiteturais — NFS-e Inference Engine

### Decisões Críticas (bloqueiam implementação)

| ID | Área | Decisão | Rationale |
|----|------|---------|-----------|
| D-01 | Data | Bootstrap limiar 0.65 via **Flyway seed** | Versionado, auditável, padrão do projeto |
| D-02 | Data | Bootstrap 12 layouts iniciais via **Flyway seed** | Idem D-01 |
| D-09 | Handoff | `StatusService.setAnalysis()` pré-popula `nfse_inference_result` com candidatos da run | Transação única, sem drift S3 vs DB |

### Decisões Importantes (moldam arquitetura)

| ID | Área | Decisão | Rationale |
|----|------|---------|-----------|
| D-03 | Scheduler | `@Scheduled(fixedDelay = ${app.inference.scheduler-delay-ms})` | Evita sobreposição em lotes grandes |
| D-04 | Scheduler | Timeout guard: 30 min configurável via `app.inference.timeout-minutes` | Flexível para volumes variados |
| D-05 | Concorrência | Inference sequencial por arquivo (POC) | Sem SLA de latência; sem complexidade de tracking paralelo |
| D-06 | Scoring | `confidence = max(score(xml, L) para todo L)` | Favorece especialização; intuitivo |
| D-07 | Scoring | Normalização por **peso máximo do layout** | Penaliza ausência de tags esperadas; reduz falso positivo |
| D-08 | Cache | `Caffeine` TTL 5 min, configurável via `app.inference.catalog-cache-ttl-minutes` | Balanceado; `@CacheEvict` manual disponível |

### Decisões Diferidas (pós-POC)

| Área | Decisão Diferida | Nota |
|------|-----------------|------|
| Segurança | Spring Security + role `ADMIN` nos endpoints admin | POC usa rede restrita + `@Tag(name="Admin")` OpenAPI |
| Concorrência | Inference paralelo com VirtualThreads | Refatoração simples quando necessário |
| Scoring | Limiar por layout (`layout_threshold`) | Coluna já existe na tabela; ativado quando necessário |

### Configurações `application.yml` (novos itens)

```yaml
app:
  inference:
    enabled: true
    scheduler-delay-ms: 30000
    timeout-minutes: 30
    catalog-cache-ttl-minutes: 5
    confidence-threshold: 0.65       # fallback se DB indisponível
```

---

## Padrões de Implementação & Regras de Consistência

### Nomenclatura — Banco de Dados

| Regra | Correto | Proibido |
|-------|---------|---------|
| Tabelas: `snake_case` plural | `nfse_layout_definition` | `NfseLayoutDefinition` |
| Colunas: `snake_case` | `confidence_score` | `confidenceScore` |
| PKs | `id BIGSERIAL` | `nfse_layout_id` |
| Índices | `idx_{tabela}_{coluna}` | `prefix_index` |
| Constraints unique | `uq_{tabela}_{coluna}` | `unique_name` |

### Nomenclatura — API REST

| Regra | Correto | Proibido |
|-------|---------|---------|
| Recursos plural kebab-case | `/api/v1/nfse-inference/layouts` | `/nfseInference/layout` |
| Path params | `{id}` | `:id`, `{layoutId}` |
| Versão obrigatória | `/api/v1/` | sem prefixo de versão |

### Estrutura de Código (OBRIGATÓRIO)

**Construtor único explícito:**
```java
@Service
public class NfseInferenceService {
    @Autowired
    public NfseInferenceService(NfseInferenceCatalogService catalog, S3Service s3, ...) { }
}
// PROIBIDO: @Autowired em campo
```

**Padrão de log do módulo:**
```java
log.info("[NFSE-INFERENCE] Scheduler iniciado — prefixos: {}", count);
log.error("[NFSE-INFERENCE] Erro ao processar {}: {}", key, e.getMessage());
```

### Todos os Agentes DEVEM

1. Construtor único explícito com `@Autowired`
2. Prefixo `[NFSE-INFERENCE]` em logs do módulo
3. 1 classe de teste por classe de produção, instanciação explícita
4. Endpoints sob `/api/v1/nfse-inference/`
5. `snake_case` DB / `camelCase` JSON
6. Nunca `@SpringBootTest` em unit tests

---

## Estrutura do Projeto & Fronteiras

### Arquivos Novos

```
controller/
  NfseInferenceConfigController.java
  NfseLayoutCatalogController.java
  dto/NfseInferenceConfigResponse.java
  dto/NfseInferenceConfigUpdateRequest.java
  dto/NfseLayoutDefinitionRequest.java
  dto/NfseLayoutDefinitionResponse.java
  dto/NfseLayoutToggleResponse.java

domain/model/
  NfseLayoutDefinition.java
  NfseInferenceResult.java
  NfseInferenceConfig.java

domain/processing/
  TagScorerEngine.java
  LayoutScoreResult.java          (record de apoio)

domain/repository/
  NfseLayoutDefinitionRepository.java
  NfseInferenceResultRepository.java
  NfseInferenceConfigRepository.java

domain/service/
  NfseInferenceService.java       (@Scheduled + orchestrator)
  NfseInferenceCatalogService.java (@Cacheable catálogo)

infrastructure/config/
  NfseInferenceProperties.java    (@ConfigurationProperties)
  CacheConfig.java                (Caffeine bean)

db/migration/
  V{n}__create_nfse_inference_tables.sql
  V{n+1}__seed_nfse_inference_config.sql
  V{n+2}__seed_nfse_layout_definitions.sql
```

### Arquivos Modificados

```
SeparatorApplication.java                       +@EnableCaching +@EnableScheduling
domain/enums/ProcessingStatus.java              +A (analysis)
domain/service/StatusService.java               +setAnalysis() +seedCandidates()
domain/service/XmlClassifierService.java        NFS-e fallback → UNKNOWN
src/main/resources/application.yml             +spring.cache + app.inference.*
```

### Testes Novos/Modificados

```
controller/NfseInferenceConfigControllerTest.java    [NOVO]
controller/NfseLayoutCatalogControllerTest.java      [NOVO]
domain/processing/TagScorerEngineTest.java           [NOVO]
domain/service/NfseInferenceServiceTest.java         [NOVO]
domain/service/NfseInferenceCatalogServiceTest.java  [NOVO]
domain/service/StatusServiceTest.java                [MODIFICAR]
domain/service/XmlClassifierServiceTest.java         [MODIFICAR]
```

### Fronteiras de Integração

**Phase 1 → Phase 2 (handoff — transação única):**
```
StatusService.setAnalysis(prefix, candidateKeys)
  → UPDATE separation_status SET status='A'
  → INSERT nfse_inference_result (prefix, file_key, original_type, final_type=null)
```

**Phase 2 → S3:**
```
NfseInferenceService → S3Service.getObject()    (leitura para scoring)
NfseInferenceService → S3Service.copyObject()   (reclassificação)
NfseInferenceService → S3Service.deleteObject() (remoção da origem)
```

**Phase 2 → Scorer:**
```
TagScorerEngine.score(xmlBytes, layouts) → LayoutScoreResult { layout, score }
confidence >= threshold → nfse | < threshold → unknown
```

**Admin → Catálogo:**
```
NfseLayoutCatalogController → NfseInferenceCatalogService → @CacheEvict imediato
NfseInferenceConfigController → NfseInferenceConfigRepository (sem cache)
```

### Fluxo de Dados

```
POST /api/v1/separation
  → SQS → SeparationListener → SeparationService
  → XmlClassifierService [NFS-e candidatos → unknown temporário]
  → StatusService.setAnalysis(prefix, candidatos)
      → status: R → A
      → nfse_inference_result: pré-populado (final_type=null)

@Scheduled(fixedDelay=30s)
  → busca prefixos status=A com resultados pendentes
  → para cada candidato:
      S3 → TagScorerEngine → decision
      → move arquivo S3
      → UPDATE nfse_inference_result.final_type
  → StatusService: A → D (sucesso) | E (falha)

Timeout guard (mesmo scheduler):
  → status=A + updated_at < now()-30min → E ("Inference timeout")
```

---

## Validação Arquitetural

### Coerência ✅

Todas as decisões tecnológicas compatíveis. Java 21 + Spring Boot 3.4.x + Caffeine + `@Scheduled` + Flyway — sem conflitos. Padrões de construtor, log e teste consistentes com codebase existente.

### Cobertura de Requisitos ✅

RF-09, RF-10 e todos os NFRs cobertos. Reutilização máxima de `S3Service`, `EncodingService`, `DocumentBuilderFactory`.

### Gaps Resolvidos

| ID | Resolução |
|----|-----------|
| G-01 | Verificar último `V{n}` Flyway antes de criar migrations |
| G-02 | `TagScorerEngine` recebe bytes pós-`EncodingService` (decodificados) |
| G-03 | `candidateKeys` vazio → direto `D`, não entra em `A` |
| G-04 | Parse exception no scorer → `score=0.0` → `unknown` |
| G-05 | Candidatos processados em páginas de 500/ciclo via `Pageable` |

### Prontidão para Implementação ✅ PRONTO

**Guia para agentes:**
1. Verificar último `V{n}` Flyway antes de criar migrations
2. `TagScorerEngine.score()` recebe bytes pós-EncodingService
3. `StatusService.setAnalysis()` só persiste `A` se candidatos não vazio
4. `TagScorerEngine.score()` captura `Exception` → `score=0.0`
5. Scheduler processa candidatos em páginas (500/ciclo)
6. Seguir padrão: construtor único, `@Autowired`, log `[NFSE-INFERENCE]`
