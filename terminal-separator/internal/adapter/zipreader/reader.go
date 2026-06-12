package zipreader

import (
	"archive/zip"
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strings"
	"time"

	"github.com/sankhya/terminal-separator/internal/usecase/ports"
)

const (
	DefaultMaxDepth     = 8
	DefaultMaxTotalSize = 10 * 1024 * 1024 * 1024 // 10 GB
)

var (
	ErrZipDepthExceeded = errors.New("profundidade máxima de zip aninhado excedida")
	ErrZipSizeExceeded  = errors.New("tamanho total descomprimido excede 10 GB")
)

// Reader implements ports.ZipReader.
type Reader struct {
	MaxDepth     int
	MaxTotalSize int64
}

// New returns a Reader with defaults.
func New() *Reader {
	return &Reader{
		MaxDepth:     DefaultMaxDepth,
		MaxTotalSize: DefaultMaxTotalSize,
	}
}

// StreamEntries streams all non-zip entries from path (and any nested zips) into the
// returned channel. Errors are sent to the error channel; both channels are closed when done.
func (r *Reader) StreamEntries(ctx context.Context, path string) (<-chan ports.ZipEntry, <-chan error) {
	out := make(chan ports.ZipEntry, 64)
	errc := make(chan error, 4)

	go func() {
		defer close(out)
		defer close(errc)

		var totalSize int64
		if err := streamZipFile(ctx, path, path, 0, r.MaxDepth, r.MaxTotalSize, &totalSize, out); err != nil {
			select {
			case errc <- err:
			default:
			}
		}
	}()

	return out, errc
}

// streamZipFile opens a zip at fsPath and recurses into nested zips.
// logicalBase is the path prefix used in ZipEntry.LogicalPath.
func streamZipFile(
	ctx context.Context,
	fsPath string,
	logicalBase string,
	depth int,
	maxDepth int,
	maxSize int64,
	totalSize *int64,
	out chan<- ports.ZipEntry,
) error {
	if depth >= maxDepth {
		return fmt.Errorf("%w (profundidade %d)", ErrZipDepthExceeded, depth)
	}

	zr, err := zip.OpenReader(fsPath)
	if err != nil {
		return fmt.Errorf("abrir zip %q: %w", fsPath, err)
	}
	defer zr.Close()

	seen := make(map[string]int) // basename → count for collision avoidance

	for _, f := range zr.File {
		if ctx.Err() != nil {
			return ctx.Err()
		}

		if f.FileInfo().IsDir() {
			continue
		}

		*totalSize += int64(f.UncompressedSize64)
		if *totalSize > maxSize {
			return ErrZipSizeExceeded
		}

		entryName := filepath.Base(f.Name)
		logicalPath := logicalBase + "!/" + f.Name

		if strings.HasSuffix(strings.ToLower(f.Name), ".zip") {
			// nested zip — extract to tmpfile and recurse
			tmp, err := extractToTmp(f)
			if err != nil {
				return fmt.Errorf("extrair zip interno %q: %w", f.Name, err)
			}
			if err := streamZipFile(ctx, tmp, logicalPath, depth+1, maxDepth, maxSize, totalSize, out); err != nil {
				os.Remove(tmp)
				return err
			}
			os.Remove(tmp)
			continue
		}

		// Buffer content now — zr will be closed after this loop returns.
		content, err := readEntryBytes(f)
		if err != nil {
			return fmt.Errorf("ler entry %q: %w", f.Name, err)
		}

		// collision handling
		uniqueName := deduplicateName(entryName, seen)

		entry := ports.ZipEntry{
			Name:        uniqueName,
			LogicalPath: logicalPath,
			Size:        int64(f.UncompressedSize64),
			Open: func() (io.ReadCloser, error) {
				return io.NopCloser(bytes.NewReader(content)), nil
			},
		}

		select {
		case out <- entry:
		case <-ctx.Done():
			return ctx.Err()
		}
	}

	return nil
}

// readEntryBytes reads all bytes from a zip.File into memory.
func readEntryBytes(f *zip.File) ([]byte, error) {
	rc, err := f.Open()
	if err != nil {
		return nil, err
	}
	defer rc.Close()
	return io.ReadAll(rc)
}

// extractToTmp writes a zip.File to a temp file and returns its path.
func extractToTmp(f *zip.File) (string, error) {
	rc, err := f.Open()
	if err != nil {
		return "", err
	}
	defer rc.Close()

	tmp, err := os.CreateTemp("", "zipreader-*.zip")
	if err != nil {
		return "", err
	}
	defer tmp.Close()

	if _, err := io.Copy(tmp, rc); err != nil {
		os.Remove(tmp.Name())
		return "", err
	}
	return tmp.Name(), nil
}

// deduplicateName returns a unique name for the entry, appending _copy_{HH-mm-ss-SSS} if seen before.
func deduplicateName(name string, seen map[string]int) string {
	if seen[name] == 0 {
		seen[name]++
		return name
	}
	seen[name]++
	ext := filepath.Ext(name)
	base := strings.TrimSuffix(name, ext)
	suffix := time.Now().Format("15-04-05-000")
	return fmt.Sprintf("%s_copy_%s%s", base, suffix, ext)
}
