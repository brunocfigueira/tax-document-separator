package usecase

import (
	"context"
	"errors"
	"fmt"
	"path/filepath"
	"time"

	httpadapter "github.com/sankhya/terminal-separator/internal/adapter/http"
	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/usecase/estimator"
	"github.com/sankhya/terminal-separator/internal/usecase/ports"
)

// EnviarResult holds the outcome of EnviarSeparacao.
type EnviarResult struct {
	FilesUploaded int
	Duration      time.Duration
	Errors        []string
	APIMessage    string // informational message from POST /api/v1/separation response body
}

// EnviarDeps groups all dependencies for EnviarSeparacao.
type EnviarDeps struct {
	API    ports.SeparatorAPI
	Health ports.HealthChecker
	Store  ports.ObjectStore
	Zip    ports.ZipReader
	Steps  ports.StepReporter
}

// EnviarSeparacao executes the full send flow:
//  1. Validate required fields + zip file
//  2. Health check separator
//  3. Pre-scan zip (count files, measure duration)
//  4. Show ETA estimate
//  5. Upload entries to S3 entry-by-entry (respects ctx cancel)
//  6. POST /api/v1/separation
func EnviarSeparacao(ctx context.Context, cfg config.Config, deps EnviarDeps) (*EnviarResult, error) {
	const totalSteps = 4

	// Step 1 — validate.
	deps.Steps.Step(1, totalSteps, "Validando configurações...")
	if missing := config.MissingRequired(cfg); len(missing) > 0 {
		return nil, fmt.Errorf("campos obrigatórios ausentes: %v", missing)
	}
	if err := config.ValidateZipPath(cfg.DirOrigem, cfg.NomeArquivo); err != nil {
		return nil, fmt.Errorf("arquivo zip inválido: %w", err)
	}

	// Step 2 — health check.
	deps.Steps.Step(2, totalSteps, "Verificando serviço separator...")
	if err := deps.Health.Check(ctx); err != nil {
		return nil, fmt.Errorf("separator indisponível: %w", err)
	}

	// Step 3 — pre-scan.
	deps.Steps.Step(3, totalSteps, "Estimando tempo de upload...")
	zipPath := filepath.Join(cfg.DirOrigem, cfg.NomeArquivo)
	totalFiles, scanDuration, err := prescanZip(ctx, zipPath, deps.Zip)
	if err != nil {
		return nil, fmt.Errorf("pré-scan do zip: %w", err)
	}
	eta := estimator.EstimateFromSample(totalFiles, totalFiles, scanDuration)
	deps.Steps.Done(estimator.FormatETALine(totalFiles, eta))

	// Step 4 — upload.
	deps.Steps.Step(4, totalSteps, "Enviando arquivos para o S3...")
	start := time.Now()
	uploaded, uploadErr := uploadEntries(ctx, zipPath, cfg.Prefix, deps.Zip, deps.Store)
	if uploadErr != nil {
		return nil, uploadErr
	}

	// POST separation.
	var apiMsg string
	if err := deps.API.StartSeparation(ctx, cfg.Prefix); err != nil {
		var info *httpadapter.ErrEnvioInfo
		if errors.As(err, &info) {
			apiMsg = info.Message
		} else {
			return nil, fmt.Errorf("iniciar separação: %w", err)
		}
	}

	deps.Steps.Done(fmt.Sprintf("Upload concluído: %d arquivos enviados", uploaded))

	return &EnviarResult{
		FilesUploaded: uploaded,
		Duration:      time.Since(start),
		APIMessage:    apiMsg,
	}, nil
}

// uploadEntries streams all entries from zipPath and uploads them to Store under prefix/.
func uploadEntries(
	ctx context.Context,
	zipPath string,
	prefix string,
	zr ports.ZipReader,
	store ports.ObjectStore,
) (int, error) {
	entries, errc := zr.StreamEntries(ctx, zipPath)
	uploaded := 0

	for {
		// Check cancel before blocking on channel to make cancellation deterministic.
		if ctx.Err() != nil {
			for range entries {
			}
			for range errc {
			}
			return uploaded, ctx.Err()
		}
		select {
		case <-ctx.Done():
			// drain channels to avoid goroutine leak
			for range entries {
			}
			for range errc {
			}
			return uploaded, ctx.Err()
		case e, ok := <-entries:
			if !ok {
				// entries channel closed — check reader errors
				for err := range errc {
					return uploaded, err
				}
				return uploaded, nil
			}
			key := prefix + "/files/" + e.Name
			rc, err := e.Open()
			if err != nil {
				return uploaded, fmt.Errorf("abrir entry %q: %w", e.Name, err)
			}
			putErr := store.PutStream(ctx, key, rc, e.Size)
			rc.Close()
			if putErr != nil {
				return uploaded, putErr
			}
			uploaded++
		}
	}
}

// prescanZip counts non-zip entries and measures scan duration for ETA.
func prescanZip(ctx context.Context, zipPath string, zr ports.ZipReader) (int, time.Duration, error) {
	start := time.Now()
	entries, errc := zr.StreamEntries(ctx, zipPath)
	count := 0
	for range entries {
		count++
	}
	for err := range errc {
		return 0, 0, err
	}
	return count, time.Since(start), nil
}
