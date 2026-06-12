# ARCHITECTURE.md

## Visão Geral

`terminal-separator` é um CLI TUI em Go que atua como frontend operacional do backend **separator** (Spring Boot Java 21). O CLI gerencia o ciclo completo de separação de XML via S3 + REST.

## Fluxo principal — Enviar Separação

```
Operador
  │
  ▼
[TUI Home] ──Enviar──▶ [Usecase: EnviarSeparacao]
                              │
                    ┌─────────┼─────────┐
                    ▼         ▼         ▼
              [ZipReader] [S3 Upload] [HealthCheck]
              extrai     envia cada   valida
              entries    entry        backend UP
                    │
                    ▼
              [SeparatorAPI]
              POST /api/v1/separation
```

## Fluxo — Acompanhar Status

```
[TUI Status] ──poll──▶ [Usecase: AcompanharStatus]
                              │
                    ┌─────────┴─────────┐
                    ▼                   ▼
              [SeparatorAPI]     [SeparatorAPI]
              GET .../status     GET .../totalizers
                    │
                    ▼
              [TUI: 2 tabelas]
              Status | Totalizadores
```

## Fluxo — Baixar Arquivos

```
[TUI Home] ──Baixar──▶ [Usecase: BaixarArquivos]
                              │
                    ┌─────────┴─────────┐
                    ▼                   ▼
              [ObjectStore]       [Downloader]
              ListByPrefix        DownloadPrefix
              (S3)                (S3 → disco)
```

## Diagrama de camadas

```
┌──────────────────────────────────────────────────┐
│  cmd/terminal-separator/main.go  (wire-up)       │
├──────────────────────────────────────────────────┤
│  internal/tui/  (home, config, status)           │
├──────────────────────────────────────────────────┤
│  internal/usecase/  (5 usecases + estimator)     │
│  internal/usecase/ports/  (interfaces)           │
├──────────────────────────────────────────────────┤
│  internal/domain/  (config, status — pure Go)    │
├──────────────────────────────────────────────────┤
│  internal/adapter/                               │
│    http/   s3/   zipreader/   fs/   configfile/  │
├──────────────────────────────────────────────────┤
│  internal/platform/                              │
│    clear   lock   logger   signal                │
├──────────────────────────────────────────────────┤
│  pkg/version/   (injetado via ldflags)           │
└──────────────────────────────────────────────────┘
```

**Regra:** dependência só desce. Nenhum pacote interno importa camada acima.

## Componentes

| Pacote | Responsabilidade |
|--------|-----------------|
| `domain/config` | Struct `Config`, validações, defaults |
| `domain/status` | `StatusResponse`, `TotalizersResponse` |
| `usecase/ports` | Interfaces que adapters implementam |
| `usecase/enviar` | Orquestra health check → zip → upload S3 → POST separator |
| `usecase/status` | Busca status + totalizadores em paralelo |
| `usecase/baixar` | Lista S3 + download paralelo com worker pool |
| `usecase/excluir_sistema` | DELETE no separator + limpa S3 |
| `usecase/excluir_download` | Remove dir de download local |
| `usecase/estimator` | Amostragem de velocidade → ETA |
| `adapter/http` | REST client para separator; HealthClient |
| `adapter/s3` | `Store` (put/list/get), `Uploader` (worker pool), `Downloader` (worker pool) |
| `adapter/zipreader` | Streaming + recursão zip-dentro-de-zip |
| `adapter/fs` | Operações filesystem local |
| `adapter/configfile` | Persiste `terminal_separator.cfg` em JSON |
| `platform/clear` | `Screen()` cross-platform (Windows + POSIX) |
| `platform/lock` | Instância única por diretório via `gofrs/flock` |
| `platform/logger` | `slog` em arquivo `logs/YYYYMMDD-HHMMSS.log` |
| `platform/signal` | `context.Context` cancelável por Ctrl+C com diálogo S/N |

## Decisões de design

| ID | Decisão | Alternativa descartada | Motivo |
|----|---------|------------------------|--------|
| D-01 | Clean Architecture com ports | MVC flat | Testabilidade: usecases sem framework |
| D-02 | Interfaces em `usecase/ports`, não em `adapter` | Interfaces junto à implementação | Posse invertida — usecase define o contrato |
| D-03 | ZipReader streaming via channel | Carregar tudo na memória | Zips grandes (> RAM disponível) |
| D-04 | Zip recursivo (zip-dentro-de-zip) | Só um nível | Requisito de negócio: arquivos aninhados |
| D-05 | Worker pool via `errgroup` + semáforo | goroutine por arquivo | Controla concorrência; cancela corretamente |
| D-06 | Colisão de nome em zip aninhado → sufixo `_copy_{HH-mm-ss-SSS}` | Sobrescrever / erro | Não perde dados; comportamento determinístico |
| D-07 | File lock por diretório | Sem lock | Evita duas instâncias corrompendo estado S3 |
| D-08 | Cancelamento via `context` propagado | Canal de quit | Idiomático Go; composável |
| D-09 | Ctrl+C dispara diálogo S/N antes de cancelar | Cancel imediato | UX: evita cancelamento acidental |
| D-10 | Log em arquivo junto ao executável | Stdout | Operador pode inspecionar sem redirecionar shell |
| D-11 | Credenciais AWS `test/test` hardcoded (dev) | Env vars / IAM | Dívida técnica DT-01; só funciona com LocalStack |
| D-12 | `SEPARATOR_API_URL` e `AWS_S3_ENDPOINT` via env | Flags CLI | Configuração sem recompilação; compatível com containers |
| D-13 | Versão injetada via `-ldflags` em build time | Arquivo de versão | Zero overhead runtime; padrão Go |
| D-14 | TUI sem biblioteca externa (Bubble Tea etc.) | Bubble Tea | Dependência zero no critical path; controle total |
| D-15 | Config persiste em JSON ao lado do executável | Registro Windows / ~/.config | Portabilidade: basta copiar a pasta |
| D-16 | Progresso por contagem de arquivos, refresh a cada 100 | Bytes | Tamanho de arquivo desconhecido até abrir zip |
| D-17 | Estimador de ETA por amostragem (janela deslizante) | ETA linear simples | Adapta a variações de velocidade de rede |
| D-18 | Timestamp nos logs do CLI sem fuso horário | Com fuso | Consistência em ambientes sem TZ configurado |

## Dependências externas

| Lib | Uso |
|-----|-----|
| `github.com/aws/aws-sdk-go-v2` | SDK S3 |
| `github.com/gofrs/flock` | File lock cross-platform |
| `golang.org/x/sync/errgroup` | Worker pool com cancelamento |
| `golang.org/x/sys/windows` | VT processing (build tag windows) |
| `golang.org/x/term` | Largura do terminal |

## Interfaces externas

| Sistema | Protocolo | Configuração |
|---------|-----------|-------------|
| separator (backend) | HTTP REST | `SEPARATOR_API_URL` (default `http://localhost:8282`) |
| S3 / LocalStack | AWS SDK | `AWS_S3_ENDPOINT` (default `http://localhost:4566`) |

Ver `BACKEND-CHANGES.md` para contrato esperado do backend e dívidas técnicas abertas.
