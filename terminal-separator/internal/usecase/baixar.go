package usecase

import (
	"context"
	"fmt"
	"path/filepath"
	"time"

	"golang.org/x/sync/errgroup"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/domain/status"
	"github.com/sankhya/terminal-separator/internal/usecase/estimator"
	"github.com/sankhya/terminal-separator/internal/usecase/ports"
)

// BaixarResult holds the outcome of BaixarArquivos.
type BaixarResult struct {
	FilesDownloaded int
	DestDir         string
	Duration        time.Duration
}

// BaixarDeps groups dependencies for BaixarArquivos.
type BaixarDeps struct {
	API        ports.SeparatorAPI
	Store      ports.ObjectStore
	Steps      ports.StepReporter
	Downloader ports.Downloader
}

// BaixarArquivos downloads all files for prefix from S3 to dirDownload/{prefix}/.
// Only proceeds when status is D (done) or E (error).
// Displays ETA estimate before starting and respects ctx cancellation.
func BaixarArquivos(ctx context.Context, cfg config.Config, deps BaixarDeps) (*BaixarResult, error) {
	const totalSteps = 4

	// Step 1 — validate.
	deps.Steps.Step(1, totalSteps, "Validando configurações...")
	if missing := config.MissingRequired(cfg); len(missing) > 0 {
		return nil, fmt.Errorf("campos obrigatórios ausentes: %v", missing)
	}

	// Step 2 — check status.
	deps.Steps.Step(2, totalSteps, "Verificando status da separação...")
	sr, err := deps.API.GetStatus(ctx, cfg.Prefix)
	if err != nil {
		return nil, err
	}
	if !sr.IsDoneOrError() {
		return nil, &ErrStatusNaoPermiteDownload{Status: sr.Status, Message: sr.Message}
	}

	// Step 3 — pre-scan (list objects for count + ETA).
	deps.Steps.Step(3, totalSteps, "Estimando tempo de download...")
	outputPrefixes := []string{
		cfg.Prefix + "/files/xml/",
		cfg.Prefix + "/files/txt/",
		cfg.Prefix + "/files/unknown/",
	}
	var totalFiles int
	for _, p := range outputPrefixes {
		keys, err := deps.Store.ListByPrefix(ctx, p)
		if err != nil {
			return nil, fmt.Errorf("listar objetos: %w", err)
		}
		totalFiles += len(keys)
	}
	eta := estimator.EstimateFromSample(totalFiles, 1, 50*time.Millisecond)
	deps.Steps.Done(estimator.FormatETALine(totalFiles, eta))

	// Step 4 — download (xml, txt, unknown in parallel).
	deps.Steps.Step(4, totalSteps, "Baixando arquivos do S3...")
	destDir := filepath.Join(cfg.DirDownload, cfg.Prefix)
	start := time.Now()

	progress := make(chan int, 64)
	downloaded := 0
	doneCh := make(chan error, 1)

	go func() {
		var g errgroup.Group
		for _, p := range outputPrefixes {
			p := p
			g.Go(func() error {
				return deps.Downloader.DownloadPrefix(ctx, p, cfg.DirDownload, cfg.PoolThreads, progress)
			})
		}
		doneCh <- g.Wait()
		close(progress)
	}()

	// Count progress.
	progressDone := make(chan struct{})
	go func() {
		defer close(progressDone)
		for n := range progress {
			downloaded += n
		}
	}()

	select {
	case err := <-doneCh:
		<-progressDone
		if err != nil {
			return nil, err
		}
	case <-ctx.Done():
		<-progressDone
		return nil, ctx.Err()
	}

	deps.Steps.Done(fmt.Sprintf("Download concluído: %d arquivos em %s", downloaded, destDir))

	return &BaixarResult{
		FilesDownloaded: downloaded,
		DestDir:         destDir,
		Duration:        time.Since(start),
	}, nil
}

// ErrStatusNaoPermiteDownload is returned when the job status does not allow download.
type ErrStatusNaoPermiteDownload struct {
	Status  status.StatusCode
	Message string
}

func (e *ErrStatusNaoPermiteDownload) Error() string {
	return fmt.Sprintf("status %s não permite download: %s", e.Status.String(), e.Message)
}
