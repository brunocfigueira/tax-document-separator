package configscreen

import (
	"fmt"
	"os"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/platform/clear"
	"github.com/sankhya/terminal-separator/internal/tui/components"
)

// ConfigSaver persists config changes.
type ConfigSaver interface {
	Save(cfg config.Config) error
	Reset() error
}

// Run is the Config screen loop. Updates *cfg in place and persists via saver.
func Run(cfg *config.Config, saver ConfigSaver) {
	for {
		clear.Screen()
		printHeader(*cfg)

		fmt.Println("-----------------------------------------")
		fmt.Println("1 - Definir Prefixo (Bucket)")
		fmt.Println("2 - Definir Diretorio Origem")
		fmt.Println("3 - Nome Arquivo Extensao zip")
		fmt.Println("4 - Definir Diretorio Download")
		fmt.Println("5 - Definir Limite de Pool Threads")
		fmt.Println("6 - Limpar Configuracoes")
		fmt.Println()
		fmt.Println("0 - Voltar")

		choice := components.ReadLine("Escolha uma opcao: ")

		switch choice {
		case "0":
			clear.Screen()
			return

		case "1":
			val := components.ReadLine("Prefixo (Bucket): ")
			tmp := *cfg
			tmp.Prefix = val
			if errs := tmp.Validate(); len(errs) > 0 {
				fmt.Println(validationMsg(errs))
				components.ReadLine("Pressione ENTER para continuar...")
				continue
			}
			cfg.Prefix = val
			saver.Save(*cfg) //nolint:errcheck

		case "2":
			val := components.ReadLine("Diretorio Origem: ")
			if err := os.MkdirAll(val, 0755); err != nil {
				fmt.Fprintf(os.Stderr, "Erro ao criar diretório: %v\n", err)
				components.ReadLine("Pressione ENTER para continuar...")
				continue
			}
			cfg.DirOrigem = val
			saver.Save(*cfg) //nolint:errcheck

		case "3":
			val := components.ReadLine("Nome Arquivo (.zip): ")
			tmp := *cfg
			tmp.NomeArquivo = val
			if errs := tmp.Validate(); len(errs) > 0 {
				fmt.Println(validationMsg(errs))
				components.ReadLine("Pressione ENTER para continuar...")
				continue
			}
			cfg.NomeArquivo = val
			saver.Save(*cfg) //nolint:errcheck
			// Show warning if zip not found but don't block saving.
			if suf := ZipStatusSuffix(*cfg); suf != "" {
				fmt.Println(suf)
				components.ReadLine("Pressione ENTER para continuar...")
			}

		case "4":
			val := components.ReadLine("Diretorio Download: ")
			if err := os.MkdirAll(val, 0755); err != nil {
				fmt.Fprintf(os.Stderr, "Erro ao criar diretório: %v\n", err)
				components.ReadLine("Pressione ENTER para continuar...")
				continue
			}
			cfg.DirDownload = val
			saver.Save(*cfg) //nolint:errcheck

		case "5":
			n := components.ReadInt("Pool Threads (atual: "+fmt.Sprintf("%d", cfg.PoolThreads)+"): ", cfg.PoolThreads)
			if n <= 0 {
				fmt.Println("[!] Pool Threads deve ser maior que zero")
				components.ReadLine("Pressione ENTER para continuar...")
				continue
			}
			cfg.PoolThreads = n
			saver.Save(*cfg) //nolint:errcheck

		case "6":
			fmt.Println("Serão apagadas as configurações:")
			fmt.Printf("  Prefixo      : %s\n", DisplayValue(cfg.Prefix))
			fmt.Printf("  Dir Origem   : %s\n", DisplayValue(cfg.DirOrigem))
			fmt.Printf("  Nome Arquivo : %s\n", DisplayValue(cfg.NomeArquivo))
			fmt.Printf("  Dir Download : %s\n", DisplayValue(cfg.DirDownload))
			fmt.Printf("  Pool Threads : %d\n", cfg.PoolThreads)
			if !components.ReadConfirmSN("Confirmar limpeza") {
				continue
			}
			saver.Reset() //nolint:errcheck
			*cfg = config.DefaultConfig()
		}
	}
}

func printHeader(cfg config.Config) {
	fmt.Println("=========================================")
	fmt.Println("       CONFIGURACOES DE AMBIENTE")
	fmt.Println("=========================================")
	fmt.Println("Configuracoes atuais:")
	fmt.Printf("- Prefixo (Bucket)    : %s\n", DisplayValue(cfg.Prefix))
	fmt.Printf("- Diretorio Origem    : %s\n", DisplayValue(cfg.DirOrigem))
	fmt.Printf("- Nome Arquivo (.zip) : %s%s\n", DisplayValue(cfg.NomeArquivo), ZipStatusSuffix(cfg))
	fmt.Printf("- Diretorio Download  : %s\n", DisplayValue(cfg.DirDownload))
	fmt.Printf("- Pool Threads        : %d\n", cfg.PoolThreads)
}
