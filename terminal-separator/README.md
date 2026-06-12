# terminal-separator

CLI TUI em Go para operar o backend **separator** (Spring Boot Java 21).
Gerencia o ciclo completo: envio de zip → separação → download dos arquivos separados.

## Pré-requisitos

- Go 1.23+
- [LocalStack](https://github.com/localstack/localstack) rodando (S3 local)
- Backend **separator** rodando e acessível

Subir infraestrutura local (diretório `separator/`):

```bash
docker compose up -d
```

## Build

```bash
# binário local (dist/terminal-separator ou dist/terminal-separator.exe)
make build

# todos os alvos (windows-amd64, linux-amd64, darwin-arm64)
make build-all

# especificar versão
VERSION=1.2.0 make build-all
```

Os binários ficam em `dist/`.

## Executar

```bash
./dist/terminal-separator
```

O executável lê a configuração de `terminal_separator.cfg` no mesmo diretório.
Na primeira execução, configure os campos obrigatórios pela tela de Configurações.

## Variáveis de ambiente

| Variável | Default | Descrição |
|----------|---------|-----------|
| `SEPARATOR_API_URL` | `http://localhost:8282` | URL base do backend separator |
| `AWS_S3_ENDPOINT` | `http://localhost:4566` | Endpoint S3 (LocalStack em dev) |
| `AWS_ACCESS_KEY_ID` | `test` | Credencial AWS (⚠ apenas LocalStack) |
| `AWS_SECRET_ACCESS_KEY` | `test` | Credencial AWS (⚠ apenas LocalStack) |
| `AWS_REGION` | `us-east-1` | Região AWS |

> **Produção:** substitua as credenciais hardcoded por IAM role ou variáveis seguras. Ver DT-01 em `BACKEND-CHANGES.md`.

## Fluxo de uso

1. **Configurar** — preencha Prefixo, Diretório de Origem, Nome do Arquivo, Diretório de Download.
2. **Enviar** — extrai o zip, faz upload para S3 e dispara a separação no backend.
3. **Acompanhar** — exibe tabelas de status e totalizadores em tempo real.
4. **Baixar** — baixa os arquivos separados do S3 para o diretório configurado.
5. **Excluir** — remove o sistema ou apenas o download local.

## Comandos Make

```bash
make build          # binário local
make build-windows  # dist/terminal-separator-windows-amd64.exe
make build-linux    # dist/terminal-separator-linux-amd64
make build-darwin   # dist/terminal-separator-darwin-arm64
make build-all      # todos os três acima
make test           # go test -race -count=1 ./...
make test-cover     # relatório HTML de cobertura
make lint           # golangci-lint run ./...
make tidy           # go mod tidy
make clean          # remove dist/ e relatórios de cobertura
```

## Logs

Gerados em `logs/` ao lado do executável, um arquivo por execução (`YYYYMMDD-HHMMSS.log`).

## Referências

- [`ARCHITECTURE.md`](ARCHITECTURE.md) — diagrama de camadas, decisões de design
- [`BACKEND-CHANGES.md`](BACKEND-CHANGES.md) — contrato esperado do backend e dívidas técnicas
- [`AGENTS.md`](AGENTS.md) — guia de navegação para agentes de IA
