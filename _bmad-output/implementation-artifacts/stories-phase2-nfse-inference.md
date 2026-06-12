# Stories — Phase 2: NFS-e Inference Engine

> **Projeto:** xml-separator  
> **Gerado em:** 2026-05-23  
> **Autor:** Amelia (BMad Senior Dev Agent)  
> **Status:** P2-01 ✅ P2-02 ✅ P2-03 ✅ P2-04 ✅ P2-05 ✅ P2-06 ✅ P2-07 ✅

---

## Ordem de Implementação

```
P2-01 → P2-02 ──┐
         P2-04 ──┤→ P2-05 → P2-06 → P2-07
         P2-03 ──┘

P2-02 e P2-04 paralelas após P2-01 mergeada.
```

---

## STORY-P2-01: Fundação de Dados — Migrations + Entidades JPA

**Status:** ✅ Concluída  
**Título:** Criar esquema de banco de dados e entidades JPA para o Motor de Inferência NFS-e

**Descrição:**
Toda a Phase 2 depende do esquema. Esta estória entrega as migrations Flyway (V5–V7) e as três entidades JPA, sem nenhuma lógica de negócio — apenas persistência verificável.

> **Nota:** Migrations existentes são V1–V4. Phase 2 inicia em V5.

**Arquivos Criados/Modificados:**
- `db/migration/V5__create_nfse_inference_tables.sql`
- `db/migration/V6__seed_nfse_inference_config.sql`
- `db/migration/V7__seed_nfse_layout_definitions.sql`
- `domain/model/NfseLayoutDefinition.java`
- `domain/model/NfseInferenceResult.java`
- `domain/model/NfseInferenceConfig.java`
- `domain/repository/NfseLayoutDefinitionRepository.java`
- `domain/repository/NfseInferenceResultRepository.java`
- `domain/repository/NfseInferenceConfigRepository.java`
- `domain/enums/ProcessingStatus.java` → adicionar valor `A`

**Critérios de Aceite:**

| ID | Critério |
|----|----------|
| AC-01-01 | V5 cria tabelas `nfse_layout_definition`, `nfse_inference_result`, `nfse_inference_config` com colunas `snake_case`; migrate sem erro em banco limpo |
| AC-01-02 | V6 insere exatamente 1 linha em `nfse_inference_config` com `confidence_threshold = 0.70` e `enabled = true` |
| AC-01-03 | V7 insere exatamente 12 layouts seed (ABRASF, NFS-e Nacional, IPM, Betha, SP, RJ, BH, DF, Uberlândia, Florianópolis, Porto Alegre, Americana) com `enabled = true` |
| AC-01-04 | `ProcessingStatus.A` existe e `ProcessingStatus.valueOf("A")` não lança exceção |
| AC-01-05 | `NfseLayoutDefinition` tem campo `List<String> tagSignatures` persistido como coluna `TEXT` (JSON serializado); null → lista vazia após `@PostLoad` |
| AC-01-06 | `NfseInferenceResult` tem FK para `nfse_layout_definition(id)` nullable; constraint `ON DELETE SET NULL` presente no DDL |
| AC-01-07 | Teste unitário `NfseLayoutDefinitionTest` valida construção via construtor, `equals/hashCode` por `id`, e que `tagSignatures` null → lista vazia após `@PostLoad` |
| AC-01-08 | Nenhum `@Autowired` de campo — apenas construtor único anotado |

---

## STORY-P2-02: Motor de Pontuação — `TagScorerEngine` + `LayoutScoreResult`

**Status:** ✅ Concluída  
**Título:** Implementar algoritmo de scoring de tags XML contra layouts NFS-e

**Descrição:**
Núcleo algorítmico puro. Nenhuma dependência de Spring, banco, S3 ou scheduler. Entrada: XML como `String` + lista de `NfseLayoutDefinition`. Saída: `List<LayoutScoreResult>` ordenada por score descendente.

**Algoritmo:**
```
score(xml, layout) = Σ(tag_found × weight) / max_weight_of_layout
weights: namespace=1.0 | root_tag=1.0 | high_specificity=0.7 | medium_specificity=0.5 | contextual=0.3
confidence = max(score(xml, L) para todo L habilitado)
confidence >= threshold → nfse | < threshold → unknown
```

**Arquivos Criados:**
- `domain/processing/LayoutScoreResult.java` (record)
- `domain/processing/TagScorerEngine.java`

**Critérios de Aceite:**

| ID | Critério |
|----|----------|
| AC-02-01 | `LayoutScoreResult` é record imutável `(NfseLayoutDefinition layout, double score)`; `score()` ∈ `[0.0, 1.0]` |
| AC-02-02 | `new TagScorerEngine()` funciona sem container Spring |
| AC-02-03 | XML malformado → score `0.0`, sem exceção propagada |
| AC-02-04 | XML com namespace ABRASF → score ≥ `0.90` |
| AC-02-05 | XML sem tags do layout → score `0.0` |
| AC-02-06 | `max_weight = 0` → score `0.0`, sem `ArithmeticException` |
| AC-02-07 | Resultado ordenado score DESC; empate determinístico por `layout.id` |
| AC-02-08 | JaCoCo ≥ 90% branches em `TagScorerEngine` |
| AC-02-09 | Layouts `enabled=false` não entram no cálculo — filtragem é responsabilidade do chamador |

---

## STORY-P2-03: Catálogo com Cache Caffeine — `NfseInferenceCatalogService`

**Status:** ✅ Concluída  
**Título:** Implementar serviço de catálogo com cache Caffeine para layouts NFS-e

**Arquivos Criados/Modificados:**
- `infrastructure/config/CacheConfig.java`
- `infrastructure/config/NfseInferenceProperties.java`
- `domain/service/NfseInferenceCatalogService.java`
- `SeparatorApplication.java` → `@EnableCaching @EnableScheduling`
- `application.yml` → `spring.cache.type=caffeine` + `app.inference.*`

**Critérios de Aceite:**

| ID | Critério |
|----|----------|
| AC-03-01 | Bean `CaffeineCache("nfseLayouts")` com TTL via `app.inference.cache.ttl-minutes` |
| AC-03-02 | `NfseInferenceProperties` com `confidenceThreshold`, `pageSize`(500), `stuckTimeoutMinutes`(30) |
| AC-03-03 | `findEnabledLayouts()` anotado `@Cacheable("nfseLayouts")` |
| AC-03-04 | `evictCache()` com `@CacheEvict(allEntries=true)` |
| AC-03-05 | Mock verifica repositório `times(1)` — segunda chamada vem do cache |
| AC-03-06 | `application.yml` com `confidence-threshold: 0.70`, `page-size: 500`, `stuck-timeout-minutes: 30` |
| AC-03-07 | Aplicação sobe sem erro após `@EnableCaching @EnableScheduling` |

---

## STORY-P2-04: Cirurgia no Classificador — NFS-e → UNKNOWN

**Status:** ✅ Concluída  
**Título:** Remover fallback NFS-e do `XmlClassifierService`

**Arquivos Modificados:**
- `domain/service/XmlClassifierService.java`
- `XmlClassifierServiceTest.java`

**Critérios de Aceite:**

| ID | Critério |
|----|----------|
| AC-04-01 | XML sem marcador determinístico → `DocumentType.UNKNOWN` |
| AC-04-02 | XML ABRASF válido → `UNKNOWN` (inferência é Phase 2) |
| AC-04-03 | Todos os testes NF-e, NFC-e, CT-e, CF-e, eSocial, EFD passam — zero regressão |
| AC-04-04 | `mvnw test -Dtest=XmlClassifierServiceTest` 100% |
| AC-04-05 | Nenhum `TODO` ou código comentado deixado |

---

## STORY-P2-05: Orquestrador — `NfseInferenceService` + `StatusService.setAnalysis()`

**Status:** ✅ Concluída  
**Título:** Implementar scheduler de inferência NFS-e com guard de timeout

**Arquivos Criados/Modificados:**
- `domain/service/StatusService.java` → `setAnalysis()` + `seedCandidates()`
- `domain/service/NfseInferenceService.java` (novo)

**Critérios de Aceite:**

| ID | Critério |
|----|----------|
| AC-05-01 | `setAnalysis(prefix, [])` → nenhuma escrita no banco |
| AC-05-02 | `@Scheduled(fixedDelayString)` — próxima run após término |
| AC-05-03 | Candidatos paginados 500/ciclo |
| AC-05-04 | Prefixo `A` por > 30 min → `status=E`, log `[NFSE-INFERENCE] timeout` |
| AC-05-05 | `confidence >= threshold` → resultado `nfse`, arquivo movido |
| AC-05-06 | `confidence < threshold` → `unknown`, `matched_layout_id = null` |
| AC-05-07 | Exception em 1 arquivo → score `0.0`, scheduler não aborta |
| AC-05-08 | Todos os logs usam prefixo `[NFSE-INFERENCE]` |
| AC-05-09 | `new NfseInferenceService(...)` — sem `@SpringBootTest` |
| AC-05-10 | `mvnw test -Dtest=NfseInferenceServiceTest,StatusServiceTest` 100% |

---

## STORY-P2-06: API Admin — Config e Catálogo

**Status:** ✅ Concluída  
**Título:** Expor endpoints REST para gestão de configuração e catálogo de layouts NFS-e

**Arquivos Criados:**
- `controller/NfseInferenceConfigController.java`
- `controller/NfseLayoutCatalogController.java`
- `controller/dto/NfseInferenceConfigResponse.java`
- `controller/dto/NfseInferenceConfigUpdateRequest.java`
- `controller/dto/NfseLayoutDefinitionRequest.java`
- `controller/dto/NfseLayoutDefinitionResponse.java`
- `controller/dto/NfseLayoutToggleResponse.java`

**Critérios de Aceite:**

| ID | Critério |
|----|----------|
| AC-06-01 | `GET /api/v1/nfse-inference/config` → 200 com `confidenceThreshold` |
| AC-06-02 | `PUT /config` com threshold fora `[0,1]` → 400 |
| AC-06-03 | `GET /layouts` → 200 com array JSON |
| AC-06-04 | `POST /layouts` → 201 com `Location` header |
| AC-06-05 | `POST /layouts` com `name` em branco → 400 |
| AC-06-06 | `PUT /layouts/{id}` id inexistente → 404 |
| AC-06-07 | `PATCH /toggle` alterna `enabled`, retorna novo valor |
| AC-06-08 | `toggle` chama `evictCache()` |
| AC-06-09 | `MockMvc` standalone — sem `@SpringBootTest` |
| AC-06-10 | Zero field injection |

---

## STORY-P2-07: Integração E2E + Hardening

**Status:** ✅ Concluída  
**Título:** Testes de integração Phase 2 e validação de contrato completo

**Arquivos Criados:**
- `NfseInferenceIntegrationTest.java` (`@SpringBootTest` permitido apenas aqui)

**Critérios de Aceite:**

| ID | Critério |
|----|----------|
| AC-07-01 | `mvnw test` 100% pass — todas P2-01 a P2-06 |
| AC-07-02 | XML ABRASF → após 1 ciclo → em `nfse/`, `confidence_score >= 0.70` |
| AC-07-03 | XML genérico → `unknown/`, `matched_layout_id IS NULL` |
| AC-07-04 | `PUT /config` atualiza threshold; scheduler usa novo valor sem restart |
| AC-07-05 | Desabilitar ABRASF → XML ABRASF vai para `unknown/` |
| AC-07-06 | Flyway V1–V7 todos `Success` |
| AC-07-07 | JaCoCo classes Phase 2 ≥ 80% linha |
