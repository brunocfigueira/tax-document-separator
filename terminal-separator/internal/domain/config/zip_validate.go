package config

import (
	"errors"
	"io"
	"os"
	"path/filepath"
)

var (
	ErrZipNotFound = errors.New("arquivo zip não encontrado")
	ErrNotAZip     = errors.New("arquivo não é um zip válido")
)

// ValidateZipPath checks that dirOrigem/nomeArquivo exists and has a valid PK magic header.
func ValidateZipPath(dirOrigem, nomeArquivo string) error {
	path := filepath.Join(dirOrigem, nomeArquivo)

	f, err := os.Open(path)
	if err != nil {
		if errors.Is(err, os.ErrNotExist) {
			return ErrZipNotFound
		}
		return err
	}
	defer f.Close()

	magic := make([]byte, 4)
	if _, err := io.ReadFull(f, magic); err != nil {
		return ErrNotAZip
	}
	// PK\x03\x04 — local file header signature
	if magic[0] != 0x50 || magic[1] != 0x4B || magic[2] != 0x03 || magic[3] != 0x04 {
		return ErrNotAZip
	}
	return nil
}
