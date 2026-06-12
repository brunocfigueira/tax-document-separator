package logger

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestFormatFilename(t *testing.T) {
	ts := time.Date(2026, 5, 29, 14, 30, 45, 123_000_000, time.UTC)
	got := formatFilename(ts)
	want := "log-2026-05-29-14-30-45-123.log"
	if got != want {
		t.Errorf("formatFilename() = %q, want %q", got, want)
	}
}

func TestFormatFilename_NoColons(t *testing.T) {
	ts := time.Now()
	name := formatFilename(ts)
	if strings.Contains(name, ":") {
		t.Errorf("filename must not contain colons (NTFS): %q", name)
	}
}

func TestNewLogger_CreatesFile(t *testing.T) {
	dir := t.TempDir()
	ts := time.Date(2026, 1, 15, 10, 5, 3, 7_000_000, time.UTC)
	logger, close, err := NewLogger(dir, ts)
	if err != nil {
		t.Fatalf("NewLogger error: %v", err)
	}
	defer close()

	logger.Info("test message", "key", "value")
	close()

	expected := filepath.Join(dir, "log-2026-01-15-10-05-03-007.log")
	data, err := os.ReadFile(expected)
	if err != nil {
		t.Fatalf("log file not found: %v", err)
	}
	if !strings.Contains(string(data), "test message") {
		t.Error("log file does not contain expected message")
	}
}

func TestNewLogger_CreatesDir(t *testing.T) {
	base := t.TempDir()
	logsDir := filepath.Join(base, "nested", "logs")
	_, close, err := NewLogger(logsDir, time.Now())
	if err != nil {
		t.Fatalf("NewLogger error: %v", err)
	}
	defer close()

	if _, err := os.Stat(logsDir); os.IsNotExist(err) {
		t.Error("logs directory was not created")
	}
}
