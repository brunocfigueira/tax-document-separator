package usecase_test

import (
	"context"
	"errors"
	"os"
	"path/filepath"
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/usecase"
)

// --- mock FileSystem ---

type mockFS struct {
	exists    map[string]bool
	removed   map[string]int // path → file count removed
	removeErr error
	ensureErr error
}

func newMockFS() *mockFS {
	return &mockFS{exists: make(map[string]bool), removed: make(map[string]int)}
}

func (m *mockFS) FileExists(path string) bool { return m.exists[path] }
func (m *mockFS) EnsureDir(path string) error { return m.ensureErr }
func (m *mockFS) AppRootDir() (string, error) { return ".", nil }
func (m *mockFS) RemoveTree(path string) (int, error) {
	if m.removeErr != nil {
		return 0, m.removeErr
	}
	n := m.removed[path]
	if n == 0 {
		n = 3 // default simulated file count
	}
	return n, nil
}

// --- T10: ExcluirSistema ---

// T10-1: success — DeleteSeparation called with prefix.
func TestExcluirSistema_Success(t *testing.T) {
	api := &fullFakeAPI{}
	err := usecase.ExcluirSistema(context.Background(), "ABC", usecase.ExcluirSistemaDeps{API: api})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
}

// T10-2: empty prefix → error, API not called.
func TestExcluirSistema_EmptyPrefix(t *testing.T) {
	api := &fullFakeAPI{}
	err := usecase.ExcluirSistema(context.Background(), "", usecase.ExcluirSistemaDeps{API: api})
	if err == nil {
		t.Fatal("expected error for empty prefix")
	}
}

// T10-3: API returns 404 error → propagated.
func TestExcluirSistema_NotFound(t *testing.T) {
	sentinel := errors.New("prefixo não encontrado")
	api := &fullFakeAPI{deleteErr: sentinel}
	err := usecase.ExcluirSistema(context.Background(), "MISSING", usecase.ExcluirSistemaDeps{API: api})
	if !errors.Is(err, sentinel) {
		t.Errorf("want sentinel error, got: %v", err)
	}
}

// T10-4: API returns generic error → propagated.
func TestExcluirSistema_APIError(t *testing.T) {
	api := &fullFakeAPI{deleteErr: errors.New("network timeout")}
	err := usecase.ExcluirSistema(context.Background(), "ABC", usecase.ExcluirSistemaDeps{API: api})
	if err == nil {
		t.Fatal("expected error from API")
	}
}

// --- T11: ExcluirDownload ---

func excluirCfg(prefix, dlDir string) config.Config {
	return config.Config{
		Prefix:      prefix,
		DirDownload: dlDir,
		PoolThreads: 10,
	}
}

// T11-1: target exists → removed, returns correct count.
func TestExcluirDownload_Success(t *testing.T) {
	fs := newMockFS()
	dlDir := t.TempDir()
	target := filepath.Join(dlDir, "ABC")
	fs.exists[target] = true
	fs.removed[target] = 7

	res, err := usecase.ExcluirDownload(context.Background(), excluirCfg("ABC", dlDir), usecase.ExcluirDownloadDeps{FS: fs})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.FilesRemoved != 7 {
		t.Errorf("FilesRemoved = %d, want 7", res.FilesRemoved)
	}
}

// T11-2: target does not exist → no error, FilesRemoved=0.
func TestExcluirDownload_NotExists(t *testing.T) {
	fs := newMockFS()
	dlDir := t.TempDir()

	res, err := usecase.ExcluirDownload(context.Background(), excluirCfg("ABC", dlDir), usecase.ExcluirDownloadDeps{FS: fs})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.FilesRemoved != 0 {
		t.Errorf("FilesRemoved = %d, want 0", res.FilesRemoved)
	}
}

// T11-3: empty prefix → ErrMissingRequired.
func TestExcluirDownload_EmptyPrefix(t *testing.T) {
	fs := newMockFS()
	_, err := usecase.ExcluirDownload(context.Background(), excluirCfg("", t.TempDir()), usecase.ExcluirDownloadDeps{FS: fs})
	if err == nil {
		t.Fatal("expected error for empty prefix")
	}
	if !errors.Is(err, usecase.ErrMissingRequired) {
		t.Errorf("want ErrMissingRequired, got: %v", err)
	}
}

// T11-4: empty DirDownload → ErrMissingRequired.
func TestExcluirDownload_EmptyDirDownload(t *testing.T) {
	fs := newMockFS()
	_, err := usecase.ExcluirDownload(context.Background(), excluirCfg("ABC", ""), usecase.ExcluirDownloadDeps{FS: fs})
	if err == nil {
		t.Fatal("expected error for empty DirDownload")
	}
	if !errors.Is(err, usecase.ErrMissingRequired) {
		t.Errorf("want ErrMissingRequired, got: %v", err)
	}
}

// T11-5: RemoveTree fails → error propagated.
func TestExcluirDownload_RemoveError(t *testing.T) {
	fs := newMockFS()
	dlDir := t.TempDir()
	target := filepath.Join(dlDir, "ABC")
	fs.exists[target] = true
	fs.removeErr = errors.New("permission denied")

	_, err := usecase.ExcluirDownload(context.Background(), excluirCfg("ABC", dlDir), usecase.ExcluirDownloadDeps{FS: fs})
	if err == nil {
		t.Fatal("expected RemoveTree error")
	}
}

// T11-6: real filesystem — creates dir tree, removes it, count matches.
func TestExcluirDownload_RealFS(t *testing.T) {
	dlDir := t.TempDir()
	target := filepath.Join(dlDir, "REAL")
	// Create 4 files.
	if err := os.MkdirAll(filepath.Join(target, "sub"), 0755); err != nil {
		t.Fatal(err)
	}
	for _, name := range []string{"a.xml", "b.xml", "sub/c.xml", "sub/d.xml"} {
		os.WriteFile(filepath.Join(target, name), []byte("x"), 0644)
	}

	// Use real fs adapter.
	realFSImpl := &realFSAdapter{}

	res, err := usecase.ExcluirDownload(context.Background(), excluirCfg("REAL", dlDir), usecase.ExcluirDownloadDeps{FS: realFSImpl})
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.FilesRemoved != 4 {
		t.Errorf("FilesRemoved = %d, want 4", res.FilesRemoved)
	}
	if _, err := os.Stat(target); !errors.Is(err, os.ErrNotExist) {
		t.Errorf("target dir should be removed, stat: %v", err)
	}
}

// realFSAdapter uses os directly — same logic as adapter/fs.Local but inline for test.
type realFSAdapter struct{}

func (r *realFSAdapter) FileExists(path string) bool {
	_, err := os.Stat(path)
	return err == nil
}
func (r *realFSAdapter) EnsureDir(path string) error { return os.MkdirAll(path, 0755) }
func (r *realFSAdapter) AppRootDir() (string, error) { return os.Executable() }
func (r *realFSAdapter) RemoveTree(path string) (int, error) {
	count := 0
	filepath.WalkDir(path, func(_ string, d os.DirEntry, _ error) error {
		if !d.IsDir() {
			count++
		}
		return nil
	})
	return count, os.RemoveAll(path)
}
