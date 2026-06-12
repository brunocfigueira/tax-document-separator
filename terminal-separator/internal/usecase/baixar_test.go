package usecase_test

import (
	"context"
	"errors"
	"path/filepath"
	"strings"
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/domain/status"
	"github.com/sankhya/terminal-separator/internal/usecase"
)

// mockDownloader implements ports.Downloader.
type mockDownloader struct {
	downloaded map[string]int // prefix → count
	err        error
	fileCount  int
}

func (m *mockDownloader) DownloadPrefix(_ context.Context, prefix, _ string, _ int, progress chan<- int) error {
	if m.err != nil {
		return m.err
	}
	for i := 0; i < m.fileCount; i++ {
		if progress != nil {
			progress <- 1
		}
	}
	if m.downloaded == nil {
		m.downloaded = make(map[string]int)
	}
	m.downloaded[prefix] = m.fileCount
	return nil
}

// mockStoreList implements ports.ObjectStore with configurable ListByPrefix.
type mockStoreList struct {
	mockStore
	keys []string
}

func (m *mockStoreList) ListByPrefix(_ context.Context, _ string) ([]string, error) {
	return m.keys, nil
}

type downloaderIface interface {
	DownloadPrefix(ctx context.Context, prefix, destDir string, poolSize int, progress chan<- int) error
}

func baixarDeps(api *fullFakeAPI, store *mockStoreList, dl downloaderIface, steps *mockSteps) usecase.BaixarDeps {
	return usecase.BaixarDeps{
		API:        api,
		Store:      store,
		Steps:      steps,
		Downloader: dl,
	}
}

func validBaixarConfig(t *testing.T) config.Config {
	t.Helper()
	return config.Config{
		Prefix:      "ABC",
		DirOrigem:   t.TempDir(),
		NomeArquivo: "ignored.zip",
		DirDownload: t.TempDir(),
		PoolThreads: 4,
	}
}

// T09-1: status D → downloads files, returns correct count and destDir.
func TestBaixarArquivos_Done(t *testing.T) {
	cfg := validBaixarConfig(t)
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusDone}}
	store := &mockStoreList{keys: []string{"ABC/files/a.xml", "ABC/files/b.xml", "ABC/files/c.xml"}, mockStore: mockStore{puts: map[string][]byte{}}}
	dl := &mockDownloader{fileCount: 3}
	steps := &mockSteps{}

	res, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, dl, steps))
	if err != nil {
		t.Fatalf("BaixarArquivos: %v", err)
	}
	if res.FilesDownloaded != 3 {
		t.Errorf("FilesDownloaded = %d, want 3", res.FilesDownloaded)
	}
	expectedDest := filepath.Join(cfg.DirDownload, cfg.Prefix)
	if res.DestDir != expectedDest {
		t.Errorf("DestDir = %q, want %q", res.DestDir, expectedDest)
	}
}

// T09-2: status E → download proceeds.
func TestBaixarArquivos_ErrorStatus(t *testing.T) {
	cfg := validBaixarConfig(t)
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusError}}
	store := &mockStoreList{keys: []string{"ABC/files/x.xml"}, mockStore: mockStore{puts: map[string][]byte{}}}
	dl := &mockDownloader{fileCount: 1}
	steps := &mockSteps{}

	_, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, dl, steps))
	if err != nil {
		t.Fatalf("expected success for status E, got: %v", err)
	}
}

// T09-3: status R → ErrStatusNaoPermiteDownload.
func TestBaixarArquivos_StatusRunning(t *testing.T) {
	cfg := validBaixarConfig(t)
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusRunning, Message: "processando"}}
	store := &mockStoreList{mockStore: mockStore{puts: map[string][]byte{}}}
	dl := &mockDownloader{}
	steps := &mockSteps{}

	_, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, dl, steps))
	if err == nil {
		t.Fatal("expected error for status R")
	}
	var target *usecase.ErrStatusNaoPermiteDownload
	if !errors.As(err, &target) {
		t.Errorf("want ErrStatusNaoPermiteDownload, got: %v", err)
	}
}

// T09-4: status A → ErrStatusNaoPermiteDownload.
func TestBaixarArquivos_StatusAnalysis(t *testing.T) {
	cfg := validBaixarConfig(t)
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusAnalysis}}
	store := &mockStoreList{mockStore: mockStore{puts: map[string][]byte{}}}
	steps := &mockSteps{}

	_, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, &mockDownloader{}, steps))
	if err == nil {
		t.Fatal("expected error for status A")
	}
}

// T09-5: missing required fields → error before API call.
func TestBaixarArquivos_MissingRequired(t *testing.T) {
	cfg := config.Config{}
	api := &fullFakeAPI{}
	store := &mockStoreList{mockStore: mockStore{puts: map[string][]byte{}}}
	steps := &mockSteps{}

	_, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, &mockDownloader{}, steps))
	if err == nil {
		t.Fatal("expected error for missing required")
	}
	if !strings.Contains(err.Error(), "obrigatórios") {
		t.Errorf("want 'obrigatórios' in error, got: %v", err)
	}
}

// T09-6: GetStatus fails → error propagated.
func TestBaixarArquivos_StatusFail(t *testing.T) {
	cfg := validBaixarConfig(t)
	api := &fullFakeAPI{statusErr: errors.New("network error")}
	store := &mockStoreList{mockStore: mockStore{puts: map[string][]byte{}}}
	steps := &mockSteps{}

	_, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, &mockDownloader{}, steps))
	if err == nil {
		t.Fatal("expected error from GetStatus")
	}
}

// T09-7: Downloader fails → error propagated.
func TestBaixarArquivos_DownloadFail(t *testing.T) {
	cfg := validBaixarConfig(t)
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusDone}}
	store := &mockStoreList{keys: []string{"ABC/files/x.xml"}, mockStore: mockStore{puts: map[string][]byte{}}}
	dl := &mockDownloader{err: errors.New("s3 unavailable")}
	steps := &mockSteps{}

	_, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, dl, steps))
	if err == nil {
		t.Fatal("expected download error")
	}
}

// T09-8: context cancel → context.Canceled.
func TestBaixarArquivos_ContextCancel(t *testing.T) {
	cfg := validBaixarConfig(t)
	ctx, cancel := context.WithCancel(context.Background())

	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusDone}}
	store := &mockStoreList{keys: []string{"ABC/files/x.xml"}, mockStore: mockStore{puts: map[string][]byte{}}}
	// Downloader that respects context.
	dl := &ctxDownloader{}
	steps := &mockSteps{}

	cancel()

	_, err := usecase.BaixarArquivos(ctx, cfg, baixarDeps(api, store, dl, steps))
	if err == nil {
		t.Fatal("expected context error")
	}
	if !errors.Is(err, context.Canceled) {
		t.Errorf("want context.Canceled, got: %v", err)
	}
}

// ctxDownloader returns ctx.Err() when context is cancelled.
type ctxDownloader struct{}

func (c *ctxDownloader) DownloadPrefix(ctx context.Context, _, _ string, _ int, _ chan<- int) error {
	return ctx.Err()
}

// T09-9: 4 steps emitted.
func TestBaixarArquivos_StepsEmitted(t *testing.T) {
	cfg := validBaixarConfig(t)
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusDone}}
	store := &mockStoreList{keys: []string{"ABC/files/a.xml"}, mockStore: mockStore{puts: map[string][]byte{}}}
	dl := &mockDownloader{fileCount: 1}
	steps := &mockSteps{}

	_, err := usecase.BaixarArquivos(context.Background(), cfg, baixarDeps(api, store, dl, steps))
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(steps.steps) != 4 {
		t.Errorf("expected 4 steps, got %d: %v", len(steps.steps), steps.steps)
	}
}
