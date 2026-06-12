package configfile

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"

	"github.com/gofrs/flock"

	"github.com/sankhya/terminal-separator/internal/domain/config"
)

const cfgFileName = "terminal_separator.cfg"

// Store persists Config as JSON in the executable's directory.
type Store struct {
	path string
	lock *flock.Flock
}

// NewStore creates a Store rooted at dir (typically AppRootDir()).
func NewStore(dir string) *Store {
	path := filepath.Join(dir, cfgFileName)
	return &Store{
		path: path,
		lock: flock.New(path + ".lock"),
	}
}

// Load reads the config file. Creates it with defaults if absent.
// Returns the loaded Config.
func (s *Store) Load() (config.Config, error) {
	if err := s.lock.Lock(); err != nil {
		return config.Config{}, fmt.Errorf("cfg lock: %w", err)
	}
	defer s.lock.Unlock() //nolint:errcheck

	data, err := os.ReadFile(s.path)
	if os.IsNotExist(err) {
		cfg := config.DefaultConfig()
		if err := s.writeUnlocked(cfg); err != nil {
			return cfg, err
		}
		return cfg, nil
	}
	if err != nil {
		return config.Config{}, err
	}

	var cfg config.Config
	if err := json.Unmarshal(data, &cfg); err != nil {
		return config.Config{}, fmt.Errorf("cfg parse: %w", err)
	}
	if cfg.PoolThreads <= 0 {
		cfg.PoolThreads = 10
	}
	return cfg, nil
}

// Save persists cfg atomically (temp file + rename).
func (s *Store) Save(cfg config.Config) error {
	if err := s.lock.Lock(); err != nil {
		return fmt.Errorf("cfg lock: %w", err)
	}
	defer s.lock.Unlock() //nolint:errcheck
	return s.writeUnlocked(cfg)
}

// Reset clears all fields and writes defaults back.
func (s *Store) Reset() error {
	return s.Save(config.DefaultConfig())
}

// writeUnlocked writes cfg atomically; caller must hold the lock.
func (s *Store) writeUnlocked(cfg config.Config) error {
	data, err := json.MarshalIndent(cfg, "", "  ")
	if err != nil {
		return err
	}

	dir := filepath.Dir(s.path)
	tmp, err := os.CreateTemp(dir, "*.cfg.tmp")
	if err != nil {
		return err
	}
	tmpName := tmp.Name()

	if _, err := tmp.Write(data); err != nil {
		tmp.Close()
		os.Remove(tmpName)
		return err
	}
	if err := tmp.Close(); err != nil {
		os.Remove(tmpName)
		return err
	}
	return os.Rename(tmpName, s.path)
}
