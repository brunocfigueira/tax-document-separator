package usecase

import (
	"context"
	"fmt"

	"github.com/sankhya/terminal-separator/internal/usecase/ports"
)

// ExcluirSistemaDeps groups dependencies for ExcluirSistema.
type ExcluirSistemaDeps struct {
	API ports.SeparatorAPI
}

// ExcluirSistema sends DELETE /api/v1/separation/{prefix}.
// Returns a typed error on 404; propagates other errors as-is.
func ExcluirSistema(ctx context.Context, prefix string, deps ExcluirSistemaDeps) error {
	if prefix == "" {
		return fmt.Errorf("prefixo não pode ser vazio")
	}
	return deps.API.DeleteSeparation(ctx, prefix)
}
