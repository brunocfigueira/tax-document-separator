package home

import (
	"context"
	"errors"
	"fmt"
	"os"

	httpadapter "github.com/sankhya/terminal-separator/internal/adapter/http"
	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/platform/clear"
	"github.com/sankhya/terminal-separator/internal/tui/components"
	"github.com/sankhya/terminal-separator/internal/usecase"
)

// Deps bundles all usecase dependencies the Home screen needs to dispatch actions.
type Deps struct {
	EnviarDeps     usecase.EnviarDeps
	StatusDeps     usecase.AcompanharStatusDeps
	BaixarDeps     usecase.BaixarDeps
	ExcluirSisDeps usecase.ExcluirSistemaDeps
	ExcluirDlDeps  usecase.ExcluirDownloadDeps
	// ConfigRunner is called when the user selects option 1 (Configurações).
	ConfigRunner func()
	// StatusRunner is called when the user selects option 3 (Acompanhar Status).
	StatusRunner func()
}

// Run is the main Home screen loop. It returns when the user chooses option 0.
func Run(ctx context.Context, cfg *config.Config, deps Deps) {
	for {
		clear.Screen()
		printHeader(*cfg)

		block := ValidationBlock(*cfg)

		fmt.Println("-----------------------------------------")
		fmt.Println("1 - Configuracoes")
		fmt.Println("2 - Enviar arquivos para separacao")
		fmt.Println("3 - Acompanhar status separacao")
		fmt.Println("4 - Baixar arquivos")
		fmt.Println("5 - Excluir arquivos - Sistema")
		fmt.Println("6 - Excluir arquivos - Diretorio Download")
		fmt.Println()
		fmt.Println("0 - Sair")

		choice := components.ReadLine("Escolha uma opcao: ")

		// Options 2-6 require valid config.
		if choice >= "2" && choice <= "6" && block != "" {
			clear.Screen()
			fmt.Println(block)
			fmt.Println()
			components.ReadLine("Pressione ENTER para continuar...")
			continue
		}

		switch choice {
		case "0":
			clear.Screen()
			return

		case "1":
			if deps.ConfigRunner != nil {
				deps.ConfigRunner()
			}

		case "2":
			clear.Screen()
			steps := &consoleStepReporter{}
			deps.EnviarDeps.Steps = steps
			result, err := usecase.EnviarSeparacao(ctx, *cfg, deps.EnviarDeps)
			if err != nil {
				fmt.Fprintf(os.Stderr, "Erro: %v\n", err)
			} else {
				fmt.Printf("Concluído: %d arquivos enviados em %s\n", result.FilesUploaded, result.Duration)
				if result.APIMessage != "" {
					fmt.Println(result.APIMessage)
				}
			}
			components.ReadLine("Pressione ENTER para continuar...")

		case "3":
			if deps.StatusRunner != nil {
				deps.StatusRunner()
			}

		case "4":
			clear.Screen()
			steps := &consoleStepReporter{}
			deps.BaixarDeps.Steps = steps
			result, err := usecase.BaixarArquivos(ctx, *cfg, deps.BaixarDeps)
			var statusErr *usecase.ErrStatusNaoPermiteDownload
			switch {
			case err == nil:
				fmt.Printf("Concluído: %d arquivos baixados em %s\n", result.FilesDownloaded, result.DestDir)
			case errors.As(err, &statusErr):
				fmt.Printf("Atenção: Download não está liberado - %s\n", statusErr.Message)
			default:
				fmt.Fprintf(os.Stderr, "Erro: %v\n", err)
			}
			components.ReadLine("Pressione ENTER para continuar...")

		case "5":
			if !components.ReadConfirmSN("Confirmar exclusão no sistema") {
				continue
			}
			err := usecase.ExcluirSistema(ctx, cfg.Prefix, deps.ExcluirSisDeps)
			var info *httpadapter.ErrExclusaoInfo
			switch {
			case err == nil:
				fmt.Println("Separação excluída do sistema.")
			case errors.As(err, &info):
				fmt.Println(info.Message)
			default:
				fmt.Fprintf(os.Stderr, "Erro: %v\n", err)
			}
			components.ReadLine("Pressione ENTER para continuar...")

		case "6":
			if !components.ReadConfirmSN("Confirmar exclusão do diretório de download") {
				continue
			}
			result, err := usecase.ExcluirDownload(ctx, *cfg, deps.ExcluirDlDeps)
			if err != nil {
				fmt.Fprintf(os.Stderr, "Erro: %v\n", err)
			} else {
				fmt.Printf("%d arquivo(s) removido(s).\n", result.FilesRemoved)
			}
			components.ReadLine("Pressione ENTER para continuar...")
		}
	}
}

func printHeader(cfg config.Config) {
	fmt.Println("=========================================")
	fmt.Println("       SEPARADOR DE ARQUIVOS")
	fmt.Println("=========================================")
	fmt.Println("Configuracoes atuais:")
	fmt.Printf("- Prefixo (Bucket)    : %s\n", orNaoDef(cfg.Prefix))
	fmt.Printf("- Diretorio Origem    : %s\n", orNaoDef(cfg.DirOrigem))
	fmt.Printf("- Nome Arquivo (.zip) : %s\n", orNaoDef(cfg.NomeArquivo))
	fmt.Printf("- Diretorio Download  : %s\n", orNaoDef(cfg.DirDownload))
	fmt.Printf("- Pool Threads        : %d\n", cfg.PoolThreads)
}

func orNaoDef(s string) string {
	if s == "" {
		return "(nao definido)"
	}
	return s
}

// consoleStepReporter prints steps to stdout.
type consoleStepReporter struct{}

func (c *consoleStepReporter) Step(cur, total int, desc string) {
	fmt.Printf("[%d/%d] %s\n", cur, total, desc)
}
func (c *consoleStepReporter) Done(desc string)             { fmt.Printf("✓ %s\n", desc) }
func (c *consoleStepReporter) Error(desc string, err error) { fmt.Printf("✗ %s: %v\n", desc, err) }
