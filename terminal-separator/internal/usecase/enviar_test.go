package usecase_test

import (
	"archive/zip"
	"bytes"
	"context"
	"errors"
	"io"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/config"
	"github.com/sankhya/terminal-separator/internal/domain/status"
	"github.com/sankhya/terminal-separator/internal/usecase"
	"github.com/sankhya/terminal-separator/internal/usecase/ports"
)

// --- mock SeparatorAPI ---

type fakeSepAPI struct {
	startErr error
	started  []string
}

func (f *fakeSepAPI) StartSeparation(_ context.Context, prefix string) error {
	f.started = append(f.started, prefix)
	return f.startErr
}
func (f *fakeSepAPI) GetStatus(_ context.Context, _ string) (*status.StatusResponse, error) {
	return nil, nil
}
func (f *fakeSepAPI) GetTotalizers(_ context.Context, _ string) (*status.TotalizersResponse, error) {
	return nil, nil
}
func (f *fakeSepAPI) DeleteSeparation(_ context.Context, _ string) error { return nil }

// --- mock HealthChecker ---

type mockHealth struct{ err error }

func (m *mockHealth) Check(_ context.Context) error { return m.err }

// --- mock ObjectStore ---

type mockStore struct {
	puts map[string][]byte
	err  error
}

func newMockStore() *mockStore { return &mockStore{puts: make(map[string][]byte)} }

func (m *mockStore) PutStream(_ context.Context, key string, body io.Reader, _ int64) error {
	if m.err != nil {
		return m.err
	}
	data, _ := io.ReadAll(body)
	m.puts[key] = data
	return nil
}
func (m *mockStore) ListByPrefix(_ context.Context, _ string) ([]string, error) { return nil, nil }
func (m *mockStore) GetObject(_ context.Context, _ string) (io.ReadCloser, error) {
	return nil, nil
}

// --- mock ZipReader ---

type mockZip struct {
	entries []ports.ZipEntry
	err     error
}

func (m *mockZip) StreamEntries(_ context.Context, _ string) (<-chan ports.ZipEntry, <-chan error) {
	out := make(chan ports.ZipEntry, len(m.entries)+1)
	errc := make(chan error, 1)
	for _, e := range m.entries {
		out <- e
	}
	close(out)
	if m.err != nil {
		errc <- m.err
	}
	close(errc)
	return out, errc
}

// --- mock StepReporter ---

type mockSteps struct {
	steps []string
	dones []string
}

func (m *mockSteps) Step(_, _ int, desc string) { m.steps = append(m.steps, desc) }
func (m *mockSteps) Done(desc string)           { m.dones = append(m.dones, desc) }
func (m *mockSteps) Error(_ string, _ error)    {}

// --- helpers ---

func makeZipEntry(name, logicalPath, content string) ports.ZipEntry {
	data := []byte(content)
	return ports.ZipEntry{
		Name:        name,
		LogicalPath: logicalPath,
		Size:        int64(len(data)),
		Open:        func() (io.ReadCloser, error) { return io.NopCloser(bytes.NewReader(data)), nil },
	}
}

func makeZipFile(t *testing.T) (dirOrigem, nomeArquivo string) {
	t.Helper()
	dir := t.TempDir()
	name := "test.zip"
	var buf bytes.Buffer
	w := zip.NewWriter(&buf)
	fw, _ := w.Create("a.xml")
	fw.Write([]byte("<root/>"))
	w.Close()
	if err := os.WriteFile(filepath.Join(dir, name), buf.Bytes(), 0644); err != nil {
		t.Fatalf("write zip: %v", err)
	}
	return dir, name
}

func validConfig(t *testing.T) config.Config {
	dir, name := makeZipFile(t)
	return config.Config{
		Prefix:      "TEST01",
		DirOrigem:   dir,
		NomeArquivo: name,
		DirDownload: t.TempDir(),
		PoolThreads: 10,
	}
}

func deps(api ports.SeparatorAPI, h ports.HealthChecker, s ports.ObjectStore, z ports.ZipReader, st ports.StepReporter) usecase.EnviarDeps {
	return usecase.EnviarDeps{API: api, Health: h, Store: s, Zip: z, Steps: st}
}

// --- tests ---

// T07-1: happy path — 3 files uploaded, StartSeparation called.
func TestEnviarSeparacao_HappyPath(t *testing.T) {
	cfg := validConfig(t)
	api := &fakeSepAPI{}
	store := newMockStore()
	zr := &mockZip{entries: []ports.ZipEntry{
		makeZipEntry("a.xml", "test.zip!/a.xml", "<NfseRps/>"),
		makeZipEntry("b.xml", "test.zip!/b.xml", "<NfseRps/>"),
		makeZipEntry("c.xml", "test.zip!/c.xml", "<NfseRps/>"),
	}}
	steps := &mockSteps{}

	result, err := usecase.EnviarSeparacao(context.Background(), cfg, deps(api, &mockHealth{}, store, zr, steps))
	if err != nil {
		t.Fatalf("EnviarSeparacao: %v", err)
	}
	if result.FilesUploaded != 3 {
		t.Errorf("FilesUploaded = %d, want 3", result.FilesUploaded)
	}
	if len(api.started) != 1 || api.started[0] != "TEST01" {
		t.Errorf("StartSeparation not called with TEST01: %v", api.started)
	}
	if len(steps.steps) != 4 {
		t.Errorf("expected 4 steps, got %d: %v", len(steps.steps), steps.steps)
	}
}

// T07-2: missing required fields → error before health check.
func TestEnviarSeparacao_MissingRequired(t *testing.T) {
	cfg := config.Config{} // all empty
	steps := &mockSteps{}

	_, err := usecase.EnviarSeparacao(context.Background(), cfg, deps(&fakeSepAPI{}, &mockHealth{}, newMockStore(), &mockZip{}, steps))
	if err == nil {
		t.Fatal("expected error for missing required fields")
	}
	if !strings.Contains(err.Error(), "obrigatórios") {
		t.Errorf("error should mention obrigatórios, got: %v", err)
	}
}

// T07-3: health check fails → returns error.
func TestEnviarSeparacao_HealthFail(t *testing.T) {
	cfg := validConfig(t)
	health := &mockHealth{err: errors.New("connection refused")}
	steps := &mockSteps{}

	_, err := usecase.EnviarSeparacao(context.Background(), cfg, deps(&fakeSepAPI{}, health, newMockStore(), &mockZip{}, steps))
	if err == nil {
		t.Fatal("expected health error")
	}
	if !strings.Contains(err.Error(), "indisponível") {
		t.Errorf("want 'indisponível' in error, got: %v", err)
	}
}

// T07-4: PutStream fails → error returned.
func TestEnviarSeparacao_UploadFail(t *testing.T) {
	cfg := validConfig(t)
	store := &mockStore{err: errors.New("s3 unavailable"), puts: map[string][]byte{}}
	zr := &mockZip{entries: []ports.ZipEntry{makeZipEntry("a.xml", "t.zip!/a.xml", "<root/>")}}
	steps := &mockSteps{}

	_, err := usecase.EnviarSeparacao(context.Background(), cfg, deps(&fakeSepAPI{}, &mockHealth{}, store, zr, steps))
	if err == nil {
		t.Fatal("expected upload error")
	}
}

// T07-5: context already cancelled → returns context.Canceled.
func TestEnviarSeparacao_ContextCancel(t *testing.T) {
	cfg := validConfig(t)
	ctx, cancel := context.WithCancel(context.Background())
	cancel()

	zr := &mockZip{entries: []ports.ZipEntry{makeZipEntry("a.xml", "t.zip!/a.xml", "<root/>")}}
	steps := &mockSteps{}

	_, err := usecase.EnviarSeparacao(ctx, cfg, deps(&fakeSepAPI{}, &mockHealth{}, newMockStore(), zr, steps))
	if err == nil {
		t.Fatal("expected context error")
	}
	if !errors.Is(err, context.Canceled) {
		t.Errorf("want context.Canceled, got: %v", err)
	}
}

// T07-6: StartSeparation fails → error returned.
func TestEnviarSeparacao_StartSeparationFail(t *testing.T) {
	cfg := validConfig(t)
	api := &fakeSepAPI{startErr: errors.New("409 conflict")}
	zr := &mockZip{entries: []ports.ZipEntry{makeZipEntry("a.xml", "t.zip!/a.xml", "<root/>")}}
	steps := &mockSteps{}

	_, err := usecase.EnviarSeparacao(context.Background(), cfg, deps(api, &mockHealth{}, newMockStore(), zr, steps))
	if err == nil {
		t.Fatal("expected start separation error")
	}
}

// T07-7: S3 keys use format prefix/logicalPath.
func TestEnviarSeparacao_KeyFormat(t *testing.T) {
	cfg := validConfig(t)
	store := newMockStore()
	zr := &mockZip{entries: []ports.ZipEntry{
		makeZipEntry("a.xml", "outer.zip!/a.xml", "<root/>"),
	}}
	steps := &mockSteps{}

	_, err := usecase.EnviarSeparacao(context.Background(), cfg, deps(&fakeSepAPI{}, &mockHealth{}, store, zr, steps))
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	expectedKey := "TEST01/outer.zip!/a.xml"
	if _, ok := store.puts[expectedKey]; !ok {
		ks := make([]string, 0, len(store.puts))
		for k := range store.puts {
			ks = append(ks, k)
		}
		t.Errorf("expected key %q in store, got: %v", expectedKey, ks)
	}
}
