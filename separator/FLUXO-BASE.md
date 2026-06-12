# FLUXO-BASE — Separação de Documentos Fiscais XML

> **Versão:** 1.0.0  
> **Objetivo:** Descrever o fluxo completo de separação, do ZIP de entrada até os arquivos classificados no S3, decomposto em fases.

---

## Visão Macro

```
Operador
  │
  ▼
[CLI terminal-separator]
  ├─ extrai ZIP localmente
  ├─ faz upload de cada arquivo para S3: {prefix}/files/
  └─ dispara POST /api/v1/separation → SQS
                                          │
                                          ▼
                               [Backend separator]
                               ┌──────────────────────────────┐
                               │ FASE 1 — Classificação       │
                               │  (síncrona, pool adaptativo) │
                               │  {prefix}/files/ → S3 tipos  │
                               └──────────────────────────────┘
                                          │
                          ┌──────────────┴──────────────┐
                          │ sem unknowns                 │ com unknowns
                          ▼                              ▼
                       status D                      status A
                          │                              │
                          │               ┌──────────────┘
                          │               ▼
                          │  [FASE 2 — Inferência NFS-e]
                          │   (assíncrona, @Scheduled)
                          │   score ≥ threshold → nfse/
                          │   score < threshold → unknown/
                          │               │
                          │               ▼
                          │           status D ou E
                          │
                          ▼
               [CLI terminal-separator]
                 ├─ polling de status
                 ├─ download dos arquivos classificados
                 └─ exclusão (sistema ou local)
```

---

## Fase 0 — Pré-processamento (CLI)

**Responsável:** `terminal-separator` (Go)

1. Operador configura: `prefix`, diretório de origem, nome do ZIP, diretório de download, pool de threads.
2. CLI extrai cada entrada do ZIP via streaming (sem descompactar o ZIP inteiro em disco).
3. Para cada arquivo extraído: upload para `s3://{prefix}/files/{nome-original}`.
4. Após todos os uploads: `POST /api/v1/separation { "prefix": "..." }`.
5. CLI exibe barra de progresso e ETA (estimativa via janela deslizante de amostras de velocidade).

**Tratamento de colisão:** arquivo com mesmo nome já presente no S3 é sobrescrito.  
**Zip-in-zip:** ZIPs internos são expandidos recursivamente antes do upload.

---

## Fase 1 — Classificação por Conteúdo (Síncrona)

**Responsável:** `SeparationService` (Java Spring Boot)

### 1.1 Recepção e Bloqueio

1. `SeparationController` recebe `POST /api/v1/separation`.
2. Publica mensagem no AWS SQS.
3. `SeparationListener` consome a mensagem e invoca `SeparationService`.
4. `StatusService.validatePrefix`: prefixo já em status `R` → HTTP 409 (rejeita nova execução concorrente).
5. `StatusService.createRunning`: DELETE de registros anteriores (`separation_status` + `nfse_inference_result`) + INSERT status `R`.

### 1.2 Listagem e Filtragem

6. `SeparationService` lista objetos S3 em `{prefix}/files/` de forma paginada (`page-size: 1000`).
7. **Filtro de entrada:** apenas objetos **direto na raiz** de `{prefix}/files/` são elegíveis.  
   Subpastas de saída (`xml/`, `txt/`, `unknown/`) são descartadas → idempotência garantida.

### 1.3 Processamento Concorrente (Pool Adaptativo)

8. Pool de workers dimensionado pelo volume total descoberto:

   | Tier | Arquivo total | `maxWorkers` | `filesPerWorker` |
   |---|---|---|---|
   | LOW | ≤ 10.000 | 4 | 3.000 |
   | MEDIUM | ≤ 50.000 | 8 | 2.000 |
   | HIGH | > 50.000 | 8 | 1.000 |

9. Pool se auto-ajusta em runtime (histerese de 2 ciclos):
   - Escala **+1 worker** se: CPU < 70%, memória < 80%, latência ≤ target, erro ≤ 2%.
   - Escala **-1 worker** se qualquer critério degradado.
   - Teto global de I/O: `Semaphore(max-concurrency = 64)`.

### 1.4 Classificação por Conteúdo

Para cada arquivo o pipeline executa:

```
Lê bytes S3
  → EncodingService: normaliza para UTF-8
      (suporta UTF-8, UTF-8 BOM, UTF-16 LE/BE, ISO-8859-1 fallback)
  → XmlClassifierService:
      ├─ tenta parse XML seguro (DocumentBuilderFactory, XXE/DTD desativados)
      │    ├─ XML válido → classifica por namespace/tag:
      │    │    NF-e, NFC-e, CT-e, CT-e OS, MDF-e, CF-e, eSocial
      │    │    Não identificado → UNKNOWN (candidato Phase 2)
      │    └─ não é XML → TxtClassifierService:
      │         ├─ heurística (amostra 4.096 bytes, rejeita NUL/controle)
      │         │    TXT plano → EFD
      │         └─ falha → UNKNOWN
  → Upload para destino S3 conforme tipo classificado
  → Registro em separation_totalizer (upsert por tipo)
```

### 1.5 Finalização da Fase 1

10. `TotalizerService` persiste totais por tipo.
11. `StatusService` decide próximo estado:
    - **Há arquivos `unknown`** → status `A` + `StatusService.setAnalysis` pré-popula `nfse_inference_result` com `final_type = NULL`.
    - **Sem `unknown`** → status `D` (concluído diretamente).

---

## Fase 2 — Inferência NFS-e (Assíncrona)

**Responsável:** `NfseInferenceService` (`@Scheduled fixedDelay`)

Ativada automaticamente quando existe prefixo com status `A`.

### 2.1 Detecção de Candidatos

1. Scheduler consulta `separation_status WHERE status = 'A'`.
2. Para cada prefixo: busca `nfse_inference_result WHERE final_type IS NULL` em páginas de 500.

### 2.2 Pontuação (TagScorerEngine)

3. Para cada candidato:
   - Lê bytes de `{prefix}/files/unknown/{arquivo}` via `S3Service`.
   - Decodifica via `EncodingService`.
   - `TagScorerEngine` pontua contra catálogo `nfse_layout_definition` (12+ layouts municipais):

     ```
     score(xml, layout) = Σ(tag_encontrada × peso) / peso_máximo_do_layout

     Pesos:
       namespace exato              → 1.0
       tag raiz característica      → 1.0
       tag de alta especificidade   → 0.7
       tag de média especificidade  → 0.5
       tag contextual               → 0.3

     confidence = max(score(xml, L)) para todos os layouts habilitados
     ```

4. **Decisão:**
   - `confidence ≥ threshold` (padrão 0.70) → move para `{prefix}/files/xml/nfse/`, `final_type = 'nfse'`.
   - `confidence < threshold` → `final_type = 'unknown'`, arquivo permanece em `{prefix}/files/unknown/`.
   - Exceção de parse XML → `score = 0.0` → `unknown`.

5. Processa candidatos **concorrentemente** dentro do batch via `CompletionService` + virtual threads.  
   Teto de I/O: `Semaphore(max-concurrency = 32)`.

### 2.3 Controle de Progresso e Timeout

6. Após cada batch de 500: `touchAnalysis(prefix)` atualiza `updatedAt` — reseta o relógio do timeout guard.
7. **Timeout guard:** prefixo em `A` sem progressão por > 30 min → `E` automático com mensagem `[NFSE-INFERENCE] timeout`.

### 2.4 Finalização da Fase 2

8. Ao esgotar `final_type IS NULL` (página vazia):
   - `TotalizerService.adjustForInference`: `nfse += inferidos`, `unknown -= inferidos`.
   - `StatusService.markDone`: grava `total_files` e `time_spent` acumulado (Phase 1 + Phase 2).
   - Transição: `A → D` (sucesso) ou `A → E` (falha).

---

## Tabela de Classificação

| Tipo | Critério de Detecção | Destino S3 |
|---|---|---|
| NF-e | XML + namespace NFe + `<mod>55</mod>` | `{prefix}/files/xml/nfe/` |
| NFC-e | XML + namespace NFe + `<mod>65</mod>` | `{prefix}/files/xml/nfce/` |
| CT-e | XML + namespace CTe + `<mod>` ≠ 67 | `{prefix}/files/xml/cte/` |
| CT-e OS | XML + namespace CTeOS **ou** CTe + `<mod>67</mod>` | `{prefix}/files/xml/cteos/` |
| MDF-e | XML + namespace MDFe (`portalfiscal.inf.br/mdfe`) | `{prefix}/files/xml/mdfe/` |
| CF-e | XML + tag raiz `<CFe>` | `{prefix}/files/xml/cfe/` |
| eSocial | XML + marcador `esocial` no conteúdo | `{prefix}/files/xml/esocial/` |
| NFS-e | Phase 2: `TagScorerEngine confidence ≥ threshold` | `{prefix}/files/xml/nfse/` |
| EFD | Arquivo `.txt` (heurística de texto plano) | `{prefix}/files/txt/efd/` |
| Unknown | XML não classificado ou extensão não reconhecida | `{prefix}/files/unknown/` |

---

## Tabela de Status

| Status | Significado | Transições possíveis |
|---|---|---|
| `R` | Running — Phase 1 em execução | → `A`, → `D`, → `E` |
| `A` | Analysis — Phase 1 concluída, Phase 2 em andamento | → `D`, → `E` |
| `D` | Done — separação concluída com sucesso | — (terminal) |
| `E` | Error — falha ou timeout | — (terminal) |

**Regra de idempotência:** `createRunning` apaga todos os registros anteriores (`separation_status` + `nfse_inference_result`) para o prefix antes de inserir novo `R` — cada run começa do zero.

---

## Pós-processamento (CLI)

**Responsável:** `terminal-separator` (Go)

1. **Polling de status:** CLI chama `GET /api/v1/separation/{prefix}/status` periodicamente.  
   Exibe status atual + totalizadores por tipo.
2. **Status `D`:** separação concluída — CLI libera opção de download.
3. **Download:** lista objetos em `{prefix}/files/**` via S3, baixa para `dirDownload` local com progresso e ETA.
4. **Exclusão do sistema:** remove registros de status/totalizer no backend (não apaga S3).
5. **Exclusão do download:** remove arquivos baixados localmente.

---

## Diagrama de Transições de Status

```
         POST /api/v1/separation
                   │
                   ▼
               ┌───────┐
               │   R   │  (Running — Phase 1)
               └───┬───┘
          ┌────────┴────────┐
          │ sem unknowns    │ com unknowns
          ▼                 ▼
      ┌───────┐         ┌───────┐
      │   D   │         │   A   │  (Analysis — Phase 2)
      └───────┘         └───┬───┘
      (terminal)     ┌──────┴──────┐
                     │ concluído   │ timeout/erro
                     ▼             ▼
                 ┌───────┐    ┌───────┐
                 │   D   │    │   E   │
                 └───────┘    └───────┘
                 (terminal)   (terminal)
```

Qualquer fase pode transitar para `E` em caso de exceção não recuperada.
