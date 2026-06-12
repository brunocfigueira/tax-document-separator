package statusscreen

import (
	"context"
	"fmt"
	"os"

	"github.com/sankhya/terminal-separator/internal/platform/clear"
	"github.com/sankhya/terminal-separator/internal/tui/components"
	"github.com/sankhya/terminal-separator/internal/usecase"
)

// Run shows status for prefix and allows the user to refresh.
func Run(ctx context.Context, prefix string, deps usecase.AcompanharStatusDeps) {
	for {
		clear.Screen()
		fmt.Println("=========================================")
		fmt.Println("       ACOMPANHAR STATUS")
		fmt.Println("=========================================")

		res, err := usecase.AcompanharStatus(ctx, prefix, deps)
		if err != nil {
			fmt.Fprintf(os.Stderr, "Erro: %v\n", err)
		} else {
			RenderStatus(os.Stdout, res)
		}

		fmt.Println()
		fmt.Println("[A] Atualizar   [0] Voltar")
		choice := components.ReadLine("Opcao: ")
		switch {
		case choice == "0":
			return
		case choice == "A" || choice == "a":
			// loop — re-fetch
		default:
			return
		}
	}
}
