package home

import (
	"fmt"
	"strings"

	"github.com/sankhya/terminal-separator/internal/domain/config"
)

// ValidationBlock returns a formatted block listing missing fields, or empty string if all present.
func ValidationBlock(cfg config.Config) string {
	missing := config.MissingRequired(cfg)
	if len(missing) == 0 {
		return ""
	}
	return fmt.Sprintf("[!] Campos obrigatórios não definidos:\n    - %s", strings.Join(missing, "\n    - "))
}
