package configscreen_test

import (
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	configscreen "github.com/sankhya/terminal-separator/internal/tui/config"
)

func TestZipStatusSuffix_NotFound(t *testing.T) {
	cfg := config.Config{DirOrigem: "/nonexistent/path", NomeArquivo: "test.zip"}
	got := configscreen.ZipStatusSuffix(cfg)
	if got == "" {
		t.Error("expected non-empty suffix for missing zip")
	}
}

func TestZipStatusSuffix_Empty(t *testing.T) {
	cfg := config.Config{}
	got := configscreen.ZipStatusSuffix(cfg)
	if got != "" {
		t.Errorf("expected empty suffix when NomeArquivo is empty, got %q", got)
	}
}

func TestDisplayValue_Empty(t *testing.T) {
	got := configscreen.DisplayValue("")
	if got != "(nao definido)" {
		t.Errorf("got %q, want (nao definido)", got)
	}
}

func TestDisplayValue_NonEmpty(t *testing.T) {
	got := configscreen.DisplayValue("ABC")
	if got != "ABC" {
		t.Errorf("got %q, want ABC", got)
	}
}
