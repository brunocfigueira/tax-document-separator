package logger

import (
	"fmt"
	"log/slog"
	"os"
	"path/filepath"
	"time"
)

// logLevel reads TS_LOG_LEVEL env var; defaults to INFO.
func logLevel() slog.Level {
	switch os.Getenv("TS_LOG_LEVEL") {
	case "DEBUG", "debug":
		return slog.LevelDebug
	case "WARN", "warn":
		return slog.LevelWarn
	case "ERROR", "error":
		return slog.LevelError
	default:
		return slog.LevelInfo
	}
}

// formatFilename returns the log filename for a given time.
// Format: log-2026-05-29-14-30-45-123.log (NTFS-safe: no colons).
func formatFilename(t time.Time) string {
	return fmt.Sprintf("log-%04d-%02d-%02d-%02d-%02d-%02d-%03d.log",
		t.Year(), t.Month(), t.Day(),
		t.Hour(), t.Minute(), t.Second(),
		t.Nanosecond()/1e6,
	)
}

// NewLogger creates a JSON slog.Logger writing to logsDir/log-<timestamp>.log.
// The second return value is a Close() function — call it via defer.
// now is injected so tests can use a fixed time.
func NewLogger(logsDir string, now time.Time) (*slog.Logger, func(), error) {
	if err := os.MkdirAll(logsDir, 0755); err != nil {
		return nil, nil, fmt.Errorf("criar diretório de logs: %w", err)
	}

	filename := filepath.Join(logsDir, formatFilename(now))
	f, err := os.OpenFile(filename, os.O_CREATE|os.O_WRONLY|os.O_APPEND, 0644)
	if err != nil {
		return nil, nil, fmt.Errorf("abrir arquivo de log: %w", err)
	}

	level := logLevel()
	handler := slog.NewJSONHandler(f, &slog.HandlerOptions{Level: level})
	logger := slog.New(handler)

	close := func() { _ = f.Close() }
	return logger, close, nil
}
