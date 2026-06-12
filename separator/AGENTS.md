# ESTRUTURA BASE — Microserviço Separator (Documento Oficial)

> **Projeto:** XML Fiscal Separator POC  
> **Versão:** 1.0.0  
> **Objetivo:** identificar e separar XMLs fiscais no S3 (LocalStack) por tipo de documento, com alta performance, resiliência e rastreabilidade.  
> **Fluxo completo detalhado:** [FLUXO-BASE.md](FLUXO-BASE.md)

---

## Stack Tecnológica

| Camada | Tecnologia |
|---|---|
| Linguagem | Java 21 |
| Framework | Spring Boot 3.4.x |
| Mensageria | AWS SQS (LocalStack) |
| Armazenamento | AWS S3 (LocalStack) |
| Banco | PostgreSQL 16 |
| Build | Maven |
| Concorrência | Virtual Threads + pool adaptativo |
| Migrações | Flyway |
| Testes | JUnit 5 + Mockito |

---

## Arquitetura do Sistema

Fluxo macro:

1. `POST /api/v1/separation` recebe `prefix`.
2. `SeparationController` apenas publica mensagem no SQS.
4. `SeparationListener` consome mensagem.
5. `SeparationService` orquestra:
   - valida bloqueio de execução em andamento (`StatusService.validatePrefix`)
   - registra status inicial `R` (`StatusService.createRunning`): apaga registros anteriores de `separation_status` e `nfse_inference_result` para o prefix, depois insere novo registro `R`
   - listagem paginada de `{prefix}/files/`
   - processamento concorrente por arquivo (qualquer extensão) **somente na raiz de `{prefix}/files/`**
   - ignora subpastas de saída (`{prefix}/files/xml/**` e `{prefix}/files/txt/**`) para evitar recontagem/reprocessamento no mesmo ciclo
   - detecção por conteúdo (não por extensão): XML → TXT → UNKNOWN
   - roteamento de saída:
      - XML: `{prefix}/files/xml/{xml_type}/`
      - TXT EFD: `{prefix}/files/txt/efd/`
      - outras extensões: `{prefix}/files/unknown/`
6. `TotalizerService` persiste totalizadores.
7. `StatusService` finaliza Phase 1:
   - Se houver arquivos `unknown` → status `A` (`total_files` e `time_spent` da Phase 1 gravados) + pré-popula `nfse_inference_result`
   - Se não houver candidatos → status `D` diretamente

**Phase 2 — NFS-e Inference (assíncrona):**

8. `NfseInferenceService` (`@Scheduled fixedDelay`) detecta prefixos com status `A`.
9. Para cada candidato (`nfse_inference_result WHERE final_type IS NULL`, paginado 500/ciclo):
   - Lê bytes do S3 via `S3Service`
   - Decodifica via `EncodingService`
   - Pontua via `TagScorerEngine` contra catálogo `nfse_layout_definition`
   - `confidence >= threshold` → move para `{prefix}/files/xml/nfse/`, `final_type='nfse'`
   - `confidence < threshold` → `final_type='unknown'`, arquivo permanece em `{prefix}/files/unknown/`
10. Ao esgotar candidatos: `TotalizerService.adjustForInference` atualiza totalizer (`nfse += inferidos`, `unknown -= inferidos`); `StatusService.markDone` grava `total_files` e `time_spent` acumulado (Phase 1 + Phase 2).
11. `StatusService` finaliza: `A → D` (sucesso) ou `A → E` (falha).
12. Timeout guard: prefixo em `A` por > 30 min → `E` automático com mensagem `"[NFSE-INFERENCE] timeout"`.

Nota técnica:

- `SeparationService` utiliza apenas construtor principal de produção com injeção explícita (`@Autowired`), evitando ambiguidade de instanciação no Spring.
- Testes instanciam a classe com parâmetros completos e explícitos.
- Idempotência de origem: apenas objetos diretamente sob `{prefix}/files/` são elegíveis para processamento; qualquer objeto em subdiretórios é descartado no filtro de entrada.
- Regra de fallback (Phase 1): se não for XML válido e não for texto plano, o arquivo é tratado como `unknown`.
- `XmlClassifierService`: NFS-e **não** é mais fallback — XMLs fiscais não identificados vão para `unknown` e são avaliados pela Phase 2.
- `TagScorerEngine`: exceção de parse XML → `score=0.0` → resultado `unknown`.

---

## Estrutura de Diretórios (resumo)

```text
separator/
├── src/main/java/com/bmad/separator/
│   ├── controller/
│   ├── listener/
│   ├── domain/processing/
│   ├── domain/service/
│   ├── domain/repository/
│   ├── domain/model/
│   └── infrastructure/config/
├── src/main/resources/
│   ├── application.yml
│   └── db/migration/
├── docker/
├── docker-compose.yml
├── Dockerfile
└── pom.xml
```

---

## Regras de Identificação por Conteúdo XML

| Tipo | Critério principal | Destino |
|---|---|---|
| NF-e | namespace NFe + `<mod>55</mod>` | `{prefix}/files/xml/nfe/` |
| NFC-e | namespace NFe + `<mod>65</mod>` | `{prefix}/files/xml/nfce/` |
| CT-e | namespace CTe + `<mod>` ≠ 67 | `{prefix}/files/xml/cte/` |
| CT-e OS | namespace CTeOS **ou** namespace CTe + `<mod>67</mod>` | `{prefix}/files/xml/cteos/` |
| MDF-e | namespace MDFe (`portalfiscal.inf.br/mdfe`) | `{prefix}/files/xml/mdfe/` |
| CF-e | tag raiz `<CFe>` | `{prefix}/files/xml/cfe/` |
| eSocial | marcador `esocial` no conteúdo | `{prefix}/files/xml/esocial/` |
| NFS-e | inferência Phase 2 (`TagScorerEngine`, `confidence ≥ threshold`) | `{prefix}/files/xml/nfse/` |
| EFD | arquivo `.txt` | `{prefix}/files/txt/efd/` |
| Unknown | XML não classificado **ou** arquivo com extensão diferente de `.xml`/`.txt` | `{prefix}/files/unknown/` |

### Detecção de tipo por conteúdo (segurança)

- XML: validação por parser XML seguro (`DocumentBuilderFactory`) com mitigação de XXE/DTD externo.
- TXT: heurística de texto plano com amostragem (`até 4096 bytes`), rejeitando `NUL` e excesso de caracteres de controle.
- UNKNOWN: qualquer conteúdo que falhar nas duas validações.

---

## Regras de Encoding

- UTF-8: mantém.
- UTF-8 BOM: remove BOM.
- UTF-16 LE/BE: converte para UTF-8.
- fallback: tenta `ISO-8859-1`.

O arquivo salvo no destino é sempre normalizado.

---

## Modelo de Dados

### `separation_status`

- Um registro por `prefix` (UNIQUE constraint em `prefix`).
- Status: `R` (running), `A` (analysis — NFS-e em inferência), `D` (done), `E` (error).
- Prefixo com status `R` bloqueia nova execução (HTTP 409).
- Status `A` indica que Phase 1 concluiu mas Phase 2 (inferência NFS-e) ainda está em andamento.
- `total_files` e `time_spent` refletem sempre o valor mais recente da execução corrente; nunca acumulam entre runs.
- A cada novo fluxo (`createRunning`): DELETE do registro anterior + INSERT de novo registro `R` — sem UPSERT.
- Campos operacionais: `message`, `total_files`, `time_spent`, `created_at`, `updated_at`.

### `separation_totalizer`

- Chave lógica única `prefix + xml_type`.
- Upsert por tipo; cada nova execução SUBSTITUI os totais (não acumula entre runs).
- Phase 2 ajusta via `TotalizerService.adjustForInference`: `nfse += inferidos`, `unknown -= inferidos`.
- Índices de apoio para consultas por prefixo/status.

### `nfse_layout_definition` _(Phase 2)_

- Catálogo de assinaturas de layouts NFS-e municipais (ABRASF, NFS-e Nacional, IPM, Betha, SP, RJ, BH, DF, Uberlândia, Florianópolis, Porto Alegre, Americana e outros).
- Campos: `name`, `namespace_patterns` (JSONB), `root_tags` (JSONB), `high_specificity_tags` (JSONB), `medium_specificity_tags` (JSONB), `contextual_tags` (JSONB), `layout_threshold` (nullable), `enabled`.
- Atualizável sem redeploy via API REST admin.

### `nfse_inference_config` _(Phase 2)_

- 1 registro fixo com limiar global de confiança (padrão `0.70`, seed V6).
- Sem exclusão — apenas atualização via `PUT /api/v1/nfse-inference/config`.
- Lido a cada ciclo do scheduler (sem restart necessário para valer).

### `nfse_inference_result` _(Phase 2)_

- Rastreabilidade por arquivo: `prefix`, `file_key`, `original_type`, `final_type`, `confidence_score`, `matched_layout`, `processed_at`.
- A cada novo fluxo (`createRunning`): DELETE de todos os registros do prefix — sem dados de runs anteriores.
- Pré-populado por `StatusService.setAnalysis()` com `final_type=null` ao final da Phase 1.
- Scheduler processa registros `WHERE final_type IS NULL` em páginas de 500.
- Ao concluir (`page.isEmpty()`): totalizer ajustado, status `A → D` com `time_spent` total (Phase 1 + Phase 2).

---

## Estratégia de Performance (Atualizada)

### 1) Paginação S3

- Processamento por páginas (`listObjectsPage`) com `continuationToken`.
- Evita carregar todos os objetos em memória.

### 2) Pool adaptativo de workers

**Implementado com orquestração em `SeparationService` e componentes dedicados em `domain.processing`.**

Sinais de ajuste:

- backlog pendente
- saúde da máquina (CPU/memória)
- latência média por arquivo
- taxa de erro

Regras:

- `targetInicial = clamp(minWorkers, maxWorkers, ceil(totalArquivosPagina / filesPerWorker))`
- escala para cima: `+1` após 2 ciclos saudáveis
- escala para baixo: `-1` após 2 ciclos degradados
- critérios saudáveis:
  - CPU `< 70%`
  - memória `< 80%`
  - latência média `<= latencyTargetMs`
  - erro `<= 2%`

### 2.1) Calibragem dinâmica por volume (implementado)

A aplicação recalibra automaticamente o perfil de processamento conforme o volume já descoberto para o prefixo:

- `LOW`: até `10.000` arquivos
- `MEDIUM`: até `50.000` arquivos
- `HIGH`: acima de `50.000` arquivos

Cada tier ajusta `maxWorkers` e `filesPerWorker` em runtime, mantendo o teto global (`max-concurrency`) e a lógica de saúde/latência.

Objetivo: usar menos recurso em lotes pequenos e escalar progressivamente para lotes grandes.

Refatoração aplicada:

- `VolumeCalibrationService`: resolve tier e configuração efetiva por volume.
- `PoolController`: regra de scale-up/scale-down com histerese.
- `SystemHealthService`: coleta de CPU/memória da aplicação.
- tipos de apoio (`AdaptivePoolConfig`, `DynamicVolumeConfig`, `ProcessingMetrics`, `ObjectProcessingResult`, `StageMetrics`, `VolumeTier`) extraídos para reduzir acoplamento e tamanho da `SeparationService`.

### 3) Controle global de concorrência

- `Semaphore` com `app.processing.max-concurrency` mantém teto global de I/O.

### 4) Reuso de conexões e retry

- Cliente S3 com pool HTTP (`max-connections`) + timeouts.
- Retry com backoff para falhas transitórias.

---

## Métricas e Observabilidade

Métricas de execução registradas no fim do processamento:

- throughput (`arquivos/s`)
- processados com sucesso/falha
- médias por etapa:
  - `read`
  - `encoding`
  - `classify`
  - `upload`
  - `total`
- quantidade de ajustes do pool adaptativo

Logs de progresso periódicos a cada `metrics-log-every`.

---

## Configurações Principais (`application.yml`)

```yaml
app:
  aws:
    http:
      max-connections: 200
  s3:
    list:
      page-size: 1000
    retry:
      max-attempts: 3
      backoff-ms: 250
  processing:
    max-concurrency: 64
    min-workers: 2
    max-workers: 12
    files-per-worker: 2000
    adjust-interval-ms: 5000
    latency-target-ms: 250
    metrics-log-every: 1000
    dynamic:
      enabled: true
      low-threshold: 10000
      medium-threshold: 50000
      low:
        max-workers: 4
        files-per-worker: 3000
      medium:
        max-workers: 8
        files-per-worker: 2000
      high:
        max-workers: 8
        files-per-worker: 1000
  inference:
    scheduler-delay-ms: 30000
    stuck-timeout-minutes: 30
    max-concurrency: 32
    page-size: 500
    cache:
      ttl-minutes: 5
    confidence-threshold: 0.65

spring:
  cache:
    type: caffeine
```

Observação: `per-prefix-concurrency` é legado e não é mais a estratégia principal.

---

## Infra Docker e Execução

Serviços esperados no ambiente local:

- `app` (Spring Boot)
- `localstack` (S3/SQS)
- `postgres`
- `localstack-web` (opcional)

Comandos úteis:

```bash
docker compose up --build
curl -X POST http://localhost:8080/api/v1/separation -H "Content-Type: application/json" -d '{"prefix":"AEDR02"}'
curl http://localhost:8080/api/v1/separation/AEDR02/status
curl "http://localhost:8080/api/v1/separation/AEDR02/totalizers?page=0&size=20"
```

### Debug Java local (setup seguro)

O debug remoto da JVM é habilitado apenas por override local, sem alterar o `docker-compose.yml` base.

Arquivo dedicado:

- `docker-compose.debug.yml`

Subida com debug:

```bash
docker compose -f docker-compose.yml -f docker-compose.debug.yml up --build
```

Configuração aplicada no override:

- `JAVA_TOOL_OPTIONS=-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005`
- mapeamento restrito a loopback local: `127.0.0.1:5005:5005`

Importante:

- não usar `docker-compose.debug.yml` em produção.
- em produção, manter porta 5005 fechada e sem `agentlib:jdwp`.

### Execução local com `mise` (obrigatório no Windows)

No diretório `C:\sk-java\AS\xml-testes\SCRIPTS_POC\xml-separator\separator`, utilize `mise` para garantir Java/Maven corretos:

```bash
cd C:\sk-java\AS\xml-testes\SCRIPTS_POC\xml-separator\separator
mise --version
mise exec -- java -version
mise exec -- mvn -v
mise exec -- mvn -DskipTests compile
mise exec -- mvn test
```

Observação:

- fora do `mise`, o ambiente pode usar Java 8 do host e causar falhas de compilação em código Java 21.

---

## Recomendações Operacionais (Windows + WSL + Docker)

- manter massa de arquivos no filesystem Linux/WSL durante processamento
- reduzir bind mount pesado para paths Windows
- configuração sugerida para carga alta:
  - `processors=12`
  - `memory=14-16GB`
  - `swap=8GB`
- iniciar com `APP_PROCESSING_MAX_WORKERS=8..12` e ajustar por p95/erro.

---

## NFS-e Inference Engine

### Visão Geral

Módulo assíncrono de inferência probabilística para classificação de XMLs NFS-e. Cada município possui layout próprio — o motor pontua XMLs candidatos contra um catálogo de assinaturas de layouts conhecidos.

### Motor de Score (TagScorerEngine)

```
score(xml, layout) = Σ(tag_encontrada × peso) / peso_máximo_do_layout

Pesos por categoria:
  namespace exato         → 1.0
  tag raiz característica → 1.0
  alta especificidade     → 0.7
  média especificidade    → 0.5
  tags contextuais        → 0.3

confidence = max(score(xml, L) para todo L habilitado no catálogo)
confidence >= threshold → nfse | < threshold → unknown
```

Exceção de parse → `score=0.0` → `unknown`.

### Catálogo Inicial (12 layouts seed)

ABRASF, NFS-e Nacional (SEFIN), IPM, Betha, São Paulo (ISS-SP), Rio de Janeiro, Belo Horizonte, Brasília (DF), Uberlândia, Florianópolis, Porto Alegre, Americana.

### Scheduler

- `@Scheduled(fixedDelay)` — próxima execução inicia após anterior terminar.
- Processa candidatos em páginas de 500/ciclo.
- Dentro de cada página, candidatos processados **concorrentemente** via `CompletionService` + virtual threads (mesmo padrão da Phase 1).
- `Semaphore` com `app.inference.max-concurrency` (padrão `32`) limita I/O S3 concorrente.
- `touchAnalysis(prefix)` atualiza `updatedAt` após cada batch — reseta o relógio do timeout guard.
- Timeout guard: prefixo em `A` sem progressão por > 30 min → `E` automático.
- Logs com prefixo `[NFSE-INFERENCE]`.

### API Admin

```
GET  /api/v1/nfse-inference/config              ← limiar atual
PUT  /api/v1/nfse-inference/config              ← atualiza limiar (sem DELETE)

GET    /api/v1/nfse-inference/layouts           ← lista layouts
GET    /api/v1/nfse-inference/layouts/{id}
POST   /api/v1/nfse-inference/layouts           ← novo layout
PUT    /api/v1/nfse-inference/layouts/{id}      ← atualiza layout
PATCH  /api/v1/nfse-inference/layouts/{id}/toggle ← ativa/desativa
```

Cache do catálogo: Caffeine TTL 5 min (configurável). `@CacheEvict` automático em save/update/toggle.

---

## Fluxo de Execução Detalhado

**Phase 1:**
1. API recebe prefixo e publica mensagem SQS.
2. Listener dispara processamento.
3. Serviço valida bloqueio e registra status `R`.
4. Serviço lista objetos por página.
5. Worker pool adaptativo processa arquivos.
6. Atualiza totalizadores.
7. Se há candidatos NFS-e/unknown → status `A` + pré-popula `nfse_inference_result`.
8. Se não há candidatos → status `D` diretamente.

**Phase 2 (assíncrona):**
9. Scheduler detecta prefixos com status `A`.
10. Por batch de 500: candidatos processados concorrentemente (CompletionService + Semaphore); lê S3 → pontua → move → atualiza resultado.
11. Após cada batch: `touchAnalysis` reseta timer do timeout guard.
12. Ao esgotar candidatos: `adjustForInference` + `markDone`.
13. Finaliza `A → D` (sucesso) ou `A → E` (falha).
14. Timeout guard: `A` sem progressão por > 30 min → `E`.
