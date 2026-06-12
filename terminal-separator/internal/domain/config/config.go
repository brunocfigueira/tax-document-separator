package config

import (
	"errors"
	"regexp"
	"strings"
)

var (
	rePrefix   = regexp.MustCompile(`^[A-Za-z0-9_\-]{1,100}$`)
	reFileName = regexp.MustCompile(`^[A-Za-z0-9_\-]+\.zip$`)
)

// Config holds all user-configurable settings persisted in terminal_separator.cfg.
type Config struct {
	Prefix      string `json:"prefix"`
	DirOrigem   string `json:"dirOrigem"`
	NomeArquivo string `json:"nomeArquivo"`
	DirDownload string `json:"dirDownload"`
	PoolThreads int    `json:"poolThreads"`
}

// DefaultConfig returns a Config with only safe defaults applied.
func DefaultConfig() Config {
	return Config{PoolThreads: 10}
}

// ValidationError carries a field name and human-readable PT-BR message.
type ValidationError struct {
	Field   string
	Message string
}

func (e ValidationError) Error() string {
	return e.Field + ": " + e.Message
}

// ValidationErrors is a slice of ValidationError implementing the error interface.
type ValidationErrors []ValidationError

func (ve ValidationErrors) Error() string {
	msgs := make([]string, len(ve))
	for i, e := range ve {
		msgs[i] = e.Error()
	}
	return strings.Join(msgs, "; ")
}

// Validate returns all validation errors for the config fields that are set.
// Empty optional fields are not validated — use MissingRequired for required-field checks.
func (c Config) Validate() ValidationErrors {
	var errs ValidationErrors

	if c.Prefix != "" && !rePrefix.MatchString(c.Prefix) {
		errs = append(errs, ValidationError{
			Field:   "Prefixo",
			Message: "deve conter apenas letras, números, hífen e sublinhado, máximo 100 caracteres",
		})
	}

	if c.NomeArquivo != "" && !reFileName.MatchString(c.NomeArquivo) {
		errs = append(errs, ValidationError{
			Field:   "Nome Arquivo",
			Message: "deve conter apenas letras, números, hífen e sublinhado, com extensão .zip",
		})
	}

	if c.PoolThreads < 0 {
		errs = append(errs, ValidationError{
			Field:   "Pool Threads",
			Message: "deve ser maior que zero",
		})
	}

	return errs
}

// EffectivePoolThreads returns PoolThreads or 10 if zero/negative.
func (c Config) EffectivePoolThreads() int {
	if c.PoolThreads <= 0 {
		return 10
	}
	return c.PoolThreads
}

// ErrInvalidField is a sentinel for callers checking field errors.
var ErrInvalidField = errors.New("campo inválido")
