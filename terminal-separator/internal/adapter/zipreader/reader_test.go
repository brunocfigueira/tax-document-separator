package zipreader_test

import (
	"archive/zip"
	"bytes"
	"context"
	"errors"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/sankhya/terminal-separator/internal/adapter/zipreader"
)

// makeSimpleZip creates a flat zip with the given file→content map in a temp dir.
func makeSimpleZip(t *testing.T, files map[string]string) string {
	t.Helper()
	var buf bytes.Buffer
	w := zip.NewWriter(&buf)
	for name, content := range files {
		fw, err := w.Create(name)
		if err != nil {
			t.Fatalf("create %s: %v", name, err)
		}
		fw.Write([]byte(content))
	}
	w.Close()

	tmp, err := os.CreateTemp(t.TempDir(), "test-*.zip")
	if err != nil {
		t.Fatal(err)
	}
	tmp.Write(buf.Bytes())
	tmp.Close()
	return tmp.Name()
}

func collectEntries(t *testing.T, path string, r *zipreader.Reader) ([]string, error) {
	t.Helper()
	ctx := context.Background()
	out, errc := r.StreamEntries(ctx, path)

	var names []string
	for e := range out {
		names = append(names, e.Name)
	}
	var firstErr error
	for err := range errc {
		if firstErr == nil {
			firstErr = err
		}
	}
	return names, firstErr
}

// T15-1: flat zip streams all non-zip entries.
func TestStreamEntries_FlatZip(t *testing.T) {
	path := makeSimpleZip(t, map[string]string{
		"a.xml": "<root/>",
		"b.xml": "<root/>",
		"c.txt": "hello",
	})

	r := zipreader.New()
	names, err := collectEntries(t, path, r)
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(names) != 3 {
		t.Errorf("want 3 entries, got %d: %v", len(names), names)
	}
}

// T15-2: ZipEntry fields populated correctly.
func TestStreamEntries_EntryFields(t *testing.T) {
	path := makeSimpleZip(t, map[string]string{
		"nfse-001.xml": "<NfseRps/>",
	})

	r := zipreader.New()
	ctx := context.Background()
	out, errc := r.StreamEntries(ctx, path)

	var entry interface{ GetName() string }
	_ = entry

	var got []interface{}
	for e := range out {
		got = append(got, e)
		// check Open works
		rc, err := e.Open()
		if err != nil {
			t.Errorf("Open: %v", err)
			continue
		}
		rc.Close()
		if e.Name == "" {
			t.Error("Name empty")
		}
		if e.LogicalPath == "" {
			t.Error("LogicalPath empty")
		}
		if e.Size <= 0 {
			t.Errorf("Size %d <= 0", e.Size)
		}
	}
	for err := range errc {
		t.Errorf("error: %v", err)
	}
	if len(got) != 1 {
		t.Errorf("want 1 entry, got %d", len(got))
	}
}

// T15-3: MaxDepth=8 default — 3-level nested zip passes.
func TestStreamEntries_Nested3Levels(t *testing.T) {
	path := buildNestedZip(t, 3)

	r := zipreader.New() // MaxDepth=8
	names, err := collectEntries(t, path, r)
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(names) == 0 {
		t.Fatal("expected at least one entry from 3-level nested zip")
	}
	found := false
	for _, n := range names {
		if n == "nfse-001.xml" {
			found = true
		}
	}
	if !found {
		t.Errorf("nfse-001.xml not found in %v", names)
	}
}

// T33-1: 6-level nested zip returns ErrZipDepthExceeded (MaxDepth=5 to trigger at 6).
func TestStreamEntries_Nested6Levels_DepthExceeded(t *testing.T) {
	path := buildNestedZip(t, 6)

	r := zipreader.New()
	r.MaxDepth = 5 // will trigger at depth 6

	_, err := collectEntries(t, path, r)
	if err == nil {
		t.Fatal("expected ErrZipDepthExceeded, got nil")
	}
	if !errors.Is(err, zipreader.ErrZipDepthExceeded) {
		t.Errorf("want ErrZipDepthExceeded, got: %v", err)
	}
}

// T33-2: logical path has correct !/  separator.
func TestStreamEntries_LogicalPath(t *testing.T) {
	// Build a 2-level zip: outer contains inner.zip which contains file.xml
	var innerBuf bytes.Buffer
	iw := zip.NewWriter(&innerBuf)
	fw, _ := iw.Create("file.xml")
	fw.Write([]byte("<root/>"))
	iw.Close()

	var outerBuf bytes.Buffer
	ow := zip.NewWriter(&outerBuf)
	fw2, _ := ow.Create("inner.zip")
	fw2.Write(innerBuf.Bytes())
	ow.Close()

	tmp, err := os.CreateTemp(t.TempDir(), "outer-*.zip")
	if err != nil {
		t.Fatal(err)
	}
	tmp.Write(outerBuf.Bytes())
	outerPath := tmp.Name()
	tmp.Close()

	r := zipreader.New()
	ctx := context.Background()
	out, errc := r.StreamEntries(ctx, outerPath)

	var logicalPaths []string
	for e := range out {
		logicalPaths = append(logicalPaths, e.LogicalPath)
	}
	for err := range errc {
		t.Errorf("error: %v", err)
	}

	if len(logicalPaths) == 0 {
		t.Fatal("no entries")
	}
	lp := logicalPaths[0]
	if !strings.Contains(lp, "!/") {
		t.Errorf("LogicalPath %q should contain !/", lp)
	}
	if !strings.HasSuffix(lp, "file.xml") {
		t.Errorf("LogicalPath %q should end with file.xml", lp)
	}
}

// T15-4: collision — two entries with same basename get unique names.
func TestStreamEntries_NameCollision(t *testing.T) {
	var buf bytes.Buffer
	w := zip.NewWriter(&buf)
	w.Create("dir1/file.xml")
	w.Create("dir2/file.xml") // same basename
	w.Close()

	tmp, err := os.CreateTemp(t.TempDir(), "collision-*.zip")
	if err != nil {
		t.Fatal(err)
	}
	tmp.Write(buf.Bytes())
	path := tmp.Name()
	tmp.Close()

	r := zipreader.New()
	names, err := collectEntries(t, path, r)
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(names) != 2 {
		t.Fatalf("want 2, got %d: %v", len(names), names)
	}
	if names[0] == names[1] {
		t.Errorf("collision not resolved: both names are %q", names[0])
	}
}

// T15-5: context cancel stops streaming.
func TestStreamEntries_ContextCancel(t *testing.T) {
	// Build a large-ish zip with many entries.
	var buf bytes.Buffer
	w := zip.NewWriter(&buf)
	for i := 0; i < 100; i++ {
		fw, _ := w.Create(filepath.Join("files", "f"+string(rune('0'+i%10))+".xml"))
		fw.Write([]byte("<root/>"))
	}
	w.Close()

	tmp, err := os.CreateTemp(t.TempDir(), "large-*.zip")
	if err != nil {
		t.Fatal(err)
	}
	tmp.Write(buf.Bytes())
	path := tmp.Name()
	tmp.Close()

	ctx, cancel := context.WithCancel(context.Background())
	r := zipreader.New()
	out, errc := r.StreamEntries(ctx, path)

	// Read one then cancel.
	<-out
	cancel()

	// Drain.
	for range out {
	}
	for range errc {
	}
	// Test passes if we don't deadlock.
}

// T15-6: ErrZipSizeExceeded when MaxTotalSize is tiny.
func TestStreamEntries_SizeExceeded(t *testing.T) {
	path := makeSimpleZip(t, map[string]string{
		"big.xml": strings.Repeat("x", 1024),
	})

	r := zipreader.New()
	r.MaxTotalSize = 100 // 100 bytes — will be exceeded

	_, err := collectEntries(t, path, r)
	if err == nil {
		t.Fatal("expected ErrZipSizeExceeded, got nil")
	}
	if !errors.Is(err, zipreader.ErrZipSizeExceeded) {
		t.Errorf("want ErrZipSizeExceeded, got: %v", err)
	}
}
