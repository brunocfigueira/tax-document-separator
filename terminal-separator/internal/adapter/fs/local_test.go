package fs

import (
	"os"
	"path/filepath"
	"testing"
)

func TestEnsureDir(t *testing.T) {
	base := t.TempDir()
	l := Local{}
	target := filepath.Join(base, "a", "b", "c")
	if err := l.EnsureDir(target); err != nil {
		t.Fatalf("EnsureDir error: %v", err)
	}
	info, err := os.Stat(target)
	if err != nil || !info.IsDir() {
		t.Error("directory not created")
	}
}

func TestFileExists(t *testing.T) {
	base := t.TempDir()
	l := Local{}
	p := filepath.Join(base, "file.txt")
	os.WriteFile(p, []byte("x"), 0644)

	if !l.FileExists(p) {
		t.Error("should exist")
	}
	if l.FileExists(filepath.Join(base, "nope.txt")) {
		t.Error("should not exist")
	}
	if l.FileExists(base) {
		t.Error("directory should not count as file")
	}
}

func TestRemoveTree(t *testing.T) {
	base := t.TempDir()
	l := Local{}
	sub := filepath.Join(base, "sub")
	os.MkdirAll(sub, 0755)
	os.WriteFile(filepath.Join(sub, "a.txt"), []byte("a"), 0644)
	os.WriteFile(filepath.Join(sub, "b.txt"), []byte("b"), 0644)

	n, err := l.RemoveTree(sub)
	if err != nil {
		t.Fatalf("RemoveTree error: %v", err)
	}
	if n != 2 {
		t.Errorf("RemoveTree removed %d files, want 2", n)
	}
	if _, err := os.Stat(sub); !os.IsNotExist(err) {
		t.Error("directory should be gone")
	}
}

func TestAppRootDir(t *testing.T) {
	l := Local{}
	dir, err := l.AppRootDir()
	if err != nil {
		t.Fatalf("AppRootDir error: %v", err)
	}
	if dir == "" {
		t.Error("AppRootDir returned empty string")
	}
	info, err := os.Stat(dir)
	if err != nil {
		t.Fatalf("AppRootDir returned non-existent path %q: %v", dir, err)
	}
	if !info.IsDir() {
		t.Errorf("AppRootDir returned non-directory %q", dir)
	}
}
