package configscreen

import (
	"fmt"

	"github.com/sankhya/terminal-separator/internal/domain/config"
)

// ZipStatusSuffix returns "[!] nao encontrado" when the zip path is invalid.
func ZipStatusSuffix(cfg config.Config) string {
	if cfg.NomeArquivo == "" {
		return ""
	}
	if err := config.ValidateZipPath(cfg.DirOrigem, cfg.NomeArquivo); err != nil {
		return "  [!] nao encontrado"
	}
	return ""
}

// DisplayValue returns the field value or "(nao definido)".
func DisplayValue(s string) string {
	if s == "" {
		return "(nao definido)"
	}
	return s
}

// validationMsg returns a non-empty string when cfg.Validate() has errors for a just-set field.
func validationMsg(errs config.ValidationErrors) string {
	if len(errs) == 0 {
		return ""
	}
	return fmt.Sprintf("[!] %s", errs[0].Message)
}
