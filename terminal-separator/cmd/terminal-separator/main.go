package main

import (
	"context"
	"fmt"
	"os"
	"time"

	"github.com/sankhya/terminal-separator/internal/adapter/configfile"
	fsadapter "github.com/sankhya/terminal-separator/internal/adapter/fs"
	httpadapter "github.com/sankhya/terminal-separator/internal/adapter/http"
	s3adapter "github.com/sankhya/terminal-separator/internal/adapter/s3"
	"github.com/sankhya/terminal-separator/internal/adapter/zipreader"
	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/platform/clear"
	"github.com/sankhya/terminal-separator/internal/platform/lock"
	"github.com/sankhya/terminal-separator/internal/platform/logger"
	"github.com/sankhya/terminal-separator/internal/platform/signal"
	configscreen "github.com/sankhya/terminal-separator/internal/tui/config"
	"github.com/sankhya/terminal-separator/internal/tui/home"
	statusscreen "github.com/sankhya/terminal-separator/internal/tui/status"
	"github.com/sankhya/terminal-separator/internal/usecase"
	"github.com/sankhya/terminal-separator/pkg/version"
)

func main() {
	// --- file lock (one instance per directory) ---
	exePath, err := os.Executable()
	if err != nil {
		fatalf("obter executável: %v", err)
	}
	exeDir := dirOf(exePath)

	unlock, err := lock.AcquireLock(exeDir)
	if err != nil {
		fatalf("%v", err)
	}
	defer unlock()

	// --- logger ---
	log, closeLog, err := logger.NewLogger(exeDir+"/logs", time.Now())
	if err != nil {
		fatalf("iniciar logger: %v", err)
	}
	defer closeLog()
	log.Info("terminal-separator iniciado", "version", version.Version)

	// --- config store ---
	cfgStore := configfile.NewStore(exeDir)
	cfg, err := cfgStore.Load()
	if err != nil {
		fatalf("carregar configuração: %v", err)
	}

	// --- cancel context (Ctrl+C → S/N dialog) ---
	ctx, cancel := signal.NewCancelContext(context.Background(), nil)
	defer cancel()

	// --- S3 store ---
	s3Store, err := s3adapter.NewStore(ctx)
	if err != nil {
		fatalf("inicializar S3: %v", err)
	}

	// --- HTTP clients ---
	sepClient := httpadapter.NewClient()
	healthClient := httpadapter.NewHealthClient()

	// --- other adapters ---
	zipReader := zipreader.New()
	fs := fsadapter.Local{}

	// --- cfgSaver satisfies configscreen.ConfigSaver ---
	cfgSaver := &cfgSaverAdapter{store: cfgStore}

	// --- assemble usecase deps ---
	enviarDeps := usecase.EnviarDeps{
		API:    sepClient,
		Health: healthClient,
		Store:  s3Store,
		Zip:    zipReader,
	}
	statusDeps := usecase.AcompanharStatusDeps{API: sepClient}
	baixarDeps := usecase.BaixarDeps{
		API:        sepClient,
		Store:      s3Store,
		Downloader: s3Store,
	}
	excluirSisDeps := usecase.ExcluirSistemaDeps{API: sepClient}
	excluirDlDeps := usecase.ExcluirDownloadDeps{FS: fs}

	// --- home deps ---
	homeDeps := home.Deps{
		EnviarDeps:     enviarDeps,
		StatusDeps:     statusDeps,
		BaixarDeps:     baixarDeps,
		ExcluirSisDeps: excluirSisDeps,
		ExcluirDlDeps:  excluirDlDeps,
		ConfigRunner: func() {
			configscreen.Run(&cfg, cfgSaver)
		},
		StatusRunner: func() {
			statusscreen.Run(ctx, cfg.Prefix, statusDeps)
		},
	}

	// --- print version header ---
	clear.Screen()
	fmt.Printf("terminal-separator  v%s\n\n", version.Version)

	// --- main loop ---
	home.Run(ctx, &cfg, homeDeps)

	log.Info("terminal-separator encerrado")
}

// cfgSaverAdapter wraps configfile.Store to satisfy configscreen.ConfigSaver.
type cfgSaverAdapter struct {
	store *configfile.Store
}

func (c *cfgSaverAdapter) Save(cfg config.Config) error { return c.store.Save(cfg) }
func (c *cfgSaverAdapter) Reset() error                 { return c.store.Reset() }

// dirOf returns the directory containing the given path.
func dirOf(path string) string {
	for i := len(path) - 1; i >= 0; i-- {
		if path[i] == '/' || path[i] == '\\' {
			return path[:i]
		}
	}
	return "."
}

func fatalf(format string, args ...any) {
	fmt.Fprintf(os.Stderr, "ERRO: "+format+"\n", args...)
	os.Exit(1)
}
