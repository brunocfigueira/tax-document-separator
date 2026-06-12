package ports

import (
	"context"
	"io"

	"github.com/sankhya/terminal-separator/internal/domain/status"
)

// SeparatorAPI is the REST interface toward the separator backend.
type SeparatorAPI interface {
	StartSeparation(ctx context.Context, prefix string) error
	GetStatus(ctx context.Context, prefix string) (*status.StatusResponse, error)
	GetTotalizers(ctx context.Context, prefix string) (*status.TotalizersResponse, error)
	DeleteSeparation(ctx context.Context, prefix string) error
}

// HealthChecker verifies the separator backend is reachable.
type HealthChecker interface {
	Check(ctx context.Context) error
}

// ObjectStore abstracts S3-compatible object storage.
type ObjectStore interface {
	PutStream(ctx context.Context, key string, body io.Reader, size int64) error
	ListByPrefix(ctx context.Context, prefix string) ([]string, error)
	GetObject(ctx context.Context, key string) (io.ReadCloser, error)
}

// ZipEntry represents a single file extracted from a zip archive (possibly nested).
type ZipEntry struct {
	Name        string // final filename
	LogicalPath string // full path including ancestor zip names, e.g. outer.zip!/inner.zip!/file.xml
	Size        int64
	Open        func() (io.ReadCloser, error)
}

// ZipReader streams entries from a zip file including nested zips.
type ZipReader interface {
	StreamEntries(ctx context.Context, path string) (<-chan ZipEntry, <-chan error)
}

// FileSystem abstracts local filesystem operations.
type FileSystem interface {
	EnsureDir(path string) error
	FileExists(path string) bool
	RemoveTree(path string) (int, error)
	AppRootDir() (string, error)
}

// ConfigStore persists user configuration.
type ConfigStore interface {
	Load() error
	Save() error
	Reset() error
}

// Downloader downloads objects from S3 to local disk.
type Downloader interface {
	DownloadPrefix(ctx context.Context, prefix, destDir string, poolSize int, progress chan<- int) error
}

// ProgressFunc is called with +1 for each completed file during long operations.
type ProgressFunc func(completed int)

// StepReporter notifies the UI of named execution steps.
type StepReporter interface {
	Step(current, total int, description string)
	Done(description string)
	Error(description string, err error)
}
