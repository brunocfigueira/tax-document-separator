package usecase

import (
	"context"
	"errors"
	"fmt"
	"path/filepath"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/usecase/ports"
)

// ErrMissingRequired is returned when a required field is absent.
var ErrMissingRequired = errors.New("campos obrigatórios ausentes")

// ExcluirResult holds the outcome of ExcluirDownload.
type ExcluirResult struct {
	FilesRemoved int
}

// ExcluirDownloadDeps groups dependencies for ExcluirDownload.
type ExcluirDownloadDeps struct {
	FS ports.FileSystem
}

// ExcluirDownload removes dirDownload/{prefix} from the local filesystem.
// Returns ErrMissingRequired when prefix or dirDownload is empty.
func ExcluirDownload(_ context.Context, cfg config.Config, deps ExcluirDownloadDeps) (*ExcluirResult, error) {
	if cfg.Prefix == "" || cfg.DirDownload == "" {
		return nil, fmt.Errorf("%w: Prefixo, Diretório Download", ErrMissingRequired)
	}

	target := filepath.Join(cfg.DirDownload, cfg.Prefix)

	if !deps.FS.FileExists(target) {
		return &ExcluirResult{FilesRemoved: 0}, nil
	}

	n, err := deps.FS.RemoveTree(target)
	if err != nil {
		return nil, fmt.Errorf("remover diretório %q: %w", target, err)
	}

	return &ExcluirResult{FilesRemoved: n}, nil
}
