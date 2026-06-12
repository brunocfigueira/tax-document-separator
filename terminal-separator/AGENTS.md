# AGENTS.md — Guia para Agentes de IA

Leia este arquivo primeiro. Ele é suficiente para navegar o projeto sem ler mais nada.

## O que é este projeto

`terminal-separator` é um CLI TUI em Go que opera o backend **separator** (Spring Boot Java 21).
O operador usa o CLI para:
1. Enviar um arquivo `.zip` (extraído e carregado no S3, depois dispara separação via REST)
2. Acompanhar o status/totalizadores da separação
3. Baixar os arquivos separados do S3 para disco
4. Excluir o sistema ou o download de um prefixo

## Layout de pacotes (Clean Architecture)

```
cmd/terminal-separator/    # main — wires everything, no business logic
internal/
  domain/
    config/                # Config struct + validações
    status/                # StatusResponse, TotalizersResponse
  usecase/
    ports/ports.go         # interfaces (SeparatorAPI, ObjectStore, ZipReader, …)
    enviar.go              # EnviarSeparacao
    status.go              # AcompanharStatus
    baixar.go              # BaixarArquivos
    excluir_sistema.go     # ExcluirSistema
    excluir_download.go    # ExcluirDownload
    estimator/             # estimador de tempo por amostragem
  adapter/
    http/                  # SeparatorClient + HealthClient (REST → separator)
    s3/                    # ObjectStore, Uploader, Downloader (aws-sdk-go-v2)
    zipreader/             # ZipReader streaming + recursão zip-dentro-de-zip
    fs/                    # FileSystem local
    configfile/            # ConfigStore (terminal_separator.cfg JSON)
  tui/
    home/                  # tela inicial
    config/                # tela de configurações
    status/                # tela acompanhar status
  platform/
    clear/                 # limpar tela cross-platform
    lock/                  # file lock por diretório (gofrs/flock)
    logger/                # slog em arquivo (logs/ junto ao executável)
    signal/                # cancelamento via Ctrl+C com diálogo S/N
pkg/
  version/version.go       # Version, Commit, BuildDate (injetados via ldflags)
```

## Regra de dependência

`domain` ← `ports` ← `usecase` ← `adapter` ← `tui`/`main`

Nenhuma camada interna importa camada externa. Adapters implementam as interfaces de `ports`.

## Ports (interfaces)

Todas em `internal/usecase/ports/ports.go`:

| Interface | Implementação |
|-----------|--------------|
| `SeparatorAPI` | `adapter/http.Client` |
| `HealthChecker` | `adapter/http.HealthClient` |
| `ObjectStore` | `adapter/s3.Store` |
| `ZipReader` | `adapter/zipreader.Reader` |
| `FileSystem` | `adapter/fs.Local` |
| `Downloader` | `adapter/s3.Downloader` |
| `ConfigStore` | `adapter/configfile.Store` |

## Configuração do usuário

Persiste em `terminal_separator.cfg` (JSON) ao lado do executável.
Campos: `prefix`, `dirOrigem`, `nomeArquivo`, `dirDownload`, `poolThreads`.
Struct: `internal/domain/config.Config`.

## Variáveis de ambiente

| Variável | Default | Uso |
|----------|---------|-----|
| `SEPARATOR_API_URL` | `http://localhost:8282` | URL base do backend separator |
| `AWS_S3_ENDPOINT` | `http://localhost:4566` | Endpoint S3 (LocalStack em dev) |
| `AWS_ACCESS_KEY_ID` | `test` | Credencial AWS (ver DT-01 em BACKEND-CHANGES.md) |
| `AWS_SECRET_ACCESS_KEY` | `test` | Credencial AWS |
| `AWS_REGION` | `us-east-1` | Região AWS |

## Como adicionar um novo usecase

1. Adicione interface ao `ports/ports.go` se precisar de novo adaptador externo.
2. Crie `internal/usecase/novo.go` com struct `NovoDeps` e função `Novo(ctx, deps)`.
3. Implemente o adaptador em `internal/adapter/`.
4. Wire em `cmd/terminal-separator/main.go`.
5. Adicione tela TUI em `internal/tui/` se necessário.

## Testes

```bash
make test          # go test -race -count=1 ./...
make test-cover    # gera coverage.html
```

Testes de adapter HTTP usam `httptest.NewServer`. Testes S3 usam servidor HTTP local simulando a API S3. Sem mocks de framework — apenas interfaces Go.

## Build

```bash
make build         # binário local em dist/
make build-all     # windows-amd64, linux-amd64, darwin-arm64
```

Binário injeta versão via `-ldflags`: `pkg/version.Version`, `.Commit`, `.BuildDate`.

## Arquivos de referência

- `ARCHITECTURE.md` — diagrama de fluxo e tabela de decisões
- `BACKEND-CHANGES.md` — contrato esperado do backend + dívidas técnicas
- `PLAN-EXCUTIONS.md` — plano de implementação com status por tarefa
