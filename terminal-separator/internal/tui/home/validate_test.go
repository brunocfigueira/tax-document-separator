package home_test

import (
	"strings"
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/tui/home"
)

func TestValidationBlock_AllMissing(t *testing.T) {
	block := home.ValidationBlock(config.Config{})
	if block == "" {
		t.Fatal("expected non-empty block when all required fields missing")
	}
	for _, field := range []string{"Prefixo", "Origem", "Arquivo", "Download"} {
		if !strings.Contains(block, field) {
			t.Errorf("block missing mention of %q:\n%s", field, block)
		}
	}
}

func TestValidationBlock_AllPresent(t *testing.T) {
	cfg := config.Config{
		Prefix:      "ABC",
		DirOrigem:   "/tmp/orig",
		NomeArquivo: "test.zip",
		DirDownload: "/tmp/dl",
		PoolThreads: 10,
	}
	block := home.ValidationBlock(cfg)
	if block != "" {
		t.Errorf("expected empty block for valid config, got:\n%s", block)
	}
}

func TestValidationBlock_PartialMissing(t *testing.T) {
	cfg := config.Config{Prefix: "ABC"} // other 3 missing
	block := home.ValidationBlock(cfg)
	if block == "" {
		t.Fatal("expected non-empty block for partial config")
	}
	if strings.Contains(block, "Prefixo") {
		t.Error("Prefixo should not appear in block when it is set")
	}
}

func TestValidationBlock_ContainsExclamation(t *testing.T) {
	block := home.ValidationBlock(config.Config{})
	if !strings.Contains(block, "[!]") {
		t.Errorf("expected [!] marker in block:\n%s", block)
	}
}
