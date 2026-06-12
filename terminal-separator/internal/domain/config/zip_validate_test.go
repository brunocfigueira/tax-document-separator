package config

import (
	"errors"
	"os"
	"path/filepath"
	"testing"
)

func TestValidateZipPath(t *testing.T) {
	dir := t.TempDir()

	// valid zip magic
	validZip := filepath.Join(dir, "valid.zip")
	os.WriteFile(validZip, []byte{0x50, 0x4B, 0x03, 0x04, 0x00}, 0644)

	// not a zip (wrong magic)
	notZip := filepath.Join(dir, "notzip.zip")
	os.WriteFile(notZip, []byte{0xFF, 0xFF, 0xFF, 0xFF}, 0644)

	tests := []struct {
		name      string
		dir       string
		file      string
		wantError error
	}{
		{"valid zip", dir, "valid.zip", nil},
		{"file not found", dir, "missing.zip", ErrZipNotFound},
		{"wrong magic", dir, "notzip.zip", ErrNotAZip},
		{"empty file", dir, "empty.zip", ErrNotAZip},
	}

	// create empty file
	os.WriteFile(filepath.Join(dir, "empty.zip"), []byte{}, 0644)

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			err := ValidateZipPath(tt.dir, tt.file)
			if tt.wantError == nil && err != nil {
				t.Fatalf("unexpected error: %v", err)
			}
			if tt.wantError != nil && !errors.Is(err, tt.wantError) {
				t.Fatalf("got %v, want %v", err, tt.wantError)
			}
		})
	}
}
