package usecase

import (
	"context"
	"fmt"

	"github.com/sankhya/terminal-separator/internal/domain/status"
	"github.com/sankhya/terminal-separator/internal/usecase/ports"
)

// StatusResult holds the outcome of AcompanharStatus.
type StatusResult struct {
	Status     *status.StatusResponse
	Totalizers *status.TotalizersResponse // non-nil only when Status.Status == D
}

// AcompanharStatusDeps groups dependencies for AcompanharStatus.
type AcompanharStatusDeps struct {
	API ports.SeparatorAPI
}

// AcompanharStatus fetches the current status for prefix.
// When status is D, also fetches totalizers and returns them in StatusResult.
// Returns a typed ErrPrefixoNaoEncontrado when the backend returns 404.
func AcompanharStatus(ctx context.Context, prefix string, deps AcompanharStatusDeps) (*StatusResult, error) {
	if prefix == "" {
		return nil, fmt.Errorf("prefixo não pode ser vazio")
	}

	sr, err := deps.API.GetStatus(ctx, prefix)
	if err != nil {
		return nil, err
	}

	result := &StatusResult{Status: sr}

	if sr.Status == status.StatusDone {
		tr, err := deps.API.GetTotalizers(ctx, prefix)
		if err != nil {
			return nil, fmt.Errorf("obter totalizadores: %w", err)
		}
		result.Totalizers = tr
	}

	return result, nil
}
