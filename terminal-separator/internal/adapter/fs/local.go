package fs

import (
	"os"
	"path/filepath"
)

// Local implements ports.FileSystem using the real OS filesystem.
type Local struct{}

// EnsureDir creates path and all parent directories if they don't exist.
func (l Local) EnsureDir(path string) error {
	return os.MkdirAll(path, 0755)
}

// FileExists returns true if the path exists (file or directory).
func (l Local) FileExists(path string) bool {
	_, err := os.Stat(path)
	return err == nil
}

// RemoveTree removes all files under path and returns how many were removed.
func (l Local) RemoveTree(path string) (int, error) {
	count := 0
	err := filepath.Walk(path, func(p string, info os.FileInfo, err error) error {
		if err != nil {
			return err
		}
		if !info.IsDir() {
			count++
		}
		return nil
	})
	if err != nil {
		return 0, err
	}
	if err := os.RemoveAll(path); err != nil {
		return 0, err
	}
	return count, nil
}

// AppRootDir returns the directory containing the running executable.
func (l Local) AppRootDir() (string, error) {
	exe, err := os.Executable()
	if err != nil {
		return "", err
	}
	return filepath.Dir(exe), nil
}
