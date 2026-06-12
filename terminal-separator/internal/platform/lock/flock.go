package lock

import (
	"errors"
	"path/filepath"

	"github.com/gofrs/flock"
)

const lockFileName = ".terminal-separator.lock"

// ErrJaEmExecucao is returned when another instance holds the lock.
var ErrJaEmExecucao = errors.New(
	"outra instância do terminal-separator já está em execução neste diretório",
)

// AcquireLock tries to acquire an exclusive file lock in dir.
// Returns an unlock function on success; ErrJaEmExecucao if already locked.
func AcquireLock(dir string) (unlock func(), err error) {
	path := filepath.Join(dir, lockFileName)
	fl := flock.New(path)

	locked, err := fl.TryLock()
	if err != nil {
		return nil, err
	}
	if !locked {
		return nil, ErrJaEmExecucao
	}

	return func() { _ = fl.Unlock() }, nil
}
