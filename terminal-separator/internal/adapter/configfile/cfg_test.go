package configfile

import (
	"os"
	"path/filepath"
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/config"
)

func TestStore_LoadDefaults(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)

	cfg, err := s.Load()
	if err != nil {
		t.Fatalf("Load error: %v", err)
	}
	if cfg.PoolThreads != 10 {
		t.Errorf("PoolThreads default = %d, want 10", cfg.PoolThreads)
	}
	if cfg.Prefix != "" {
		t.Error("Prefix should be empty on first load")
	}
}

func TestStore_SaveAndLoad(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)

	original := config.Config{
		Prefix:      "NFSE",
		DirOrigem:   "/tmp/input",
		NomeArquivo: "notas.zip",
		DirDownload: "/tmp/output",
		PoolThreads: 20,
	}
	if err := s.Save(original); err != nil {
		t.Fatalf("Save error: %v", err)
	}

	loaded, err := s.Load()
	if err != nil {
		t.Fatalf("Load error: %v", err)
	}
	if loaded != original {
		t.Errorf("loaded = %+v, want %+v", loaded, original)
	}
}

func TestStore_Reset(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)

	s.Save(config.Config{Prefix: "X", PoolThreads: 20})
	if err := s.Reset(); err != nil {
		t.Fatalf("Reset error: %v", err)
	}

	cfg, _ := s.Load()
	if cfg.Prefix != "" {
		t.Error("Prefix should be empty after reset")
	}
	if cfg.PoolThreads != 10 {
		t.Errorf("PoolThreads after reset = %d, want 10", cfg.PoolThreads)
	}
}

func TestStore_Load_PoolThreadsZeroFixed(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)

	// Write a config with PoolThreads=0 to trigger the fix-up on Load.
	s.Save(config.Config{Prefix: "A", PoolThreads: 0})

	cfg, err := s.Load()
	if err != nil {
		t.Fatalf("Load error: %v", err)
	}
	if cfg.PoolThreads != 10 {
		t.Errorf("PoolThreads after load with 0 = %d, want 10", cfg.PoolThreads)
	}
}

func TestStore_Load_CorruptedJSON(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)

	// Write garbage directly so Load hits the unmarshal error path.
	os.WriteFile(filepath.Join(dir, "terminal_separator.cfg"), []byte("{bad json"), 0644)

	_, err := s.Load()
	if err == nil {
		t.Fatal("expected error for corrupted JSON")
	}
}

func TestStore_Load_ExistingFile(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)

	want := config.Config{Prefix: "NFSE", PoolThreads: 5}
	s.Save(want)

	// Second load should read from existing file, not recreate.
	got, err := s.Load()
	if err != nil {
		t.Fatalf("Load error: %v", err)
	}
	if got != want {
		t.Errorf("got %+v, want %+v", got, want)
	}
}

func TestStore_Save_DirGone(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)
	// Remove the directory so the lock file path becomes unreachable.
	os.RemoveAll(dir)

	err := s.Save(config.Config{Prefix: "X"})
	if err == nil {
		t.Fatal("expected error when directory is gone")
	}
}

func TestStore_writeUnlocked_CreateTempFail(t *testing.T) {
	dir := t.TempDir()
	s := NewStore(dir)

	// Prime the lock by running a Load (creates lock file).
	s.Load()

	// Now replace the directory with a file of the same name so CreateTemp fails.
	os.RemoveAll(dir)
	os.WriteFile(dir, []byte("block"), 0644)
	t.Cleanup(func() { os.Remove(dir) })

	err := s.Save(config.Config{Prefix: "Y"})
	if err == nil {
		t.Fatal("expected error when dir replaced by file")
	}
}
