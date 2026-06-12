package lock

import (
	"errors"
	"testing"
)

func TestAcquireLock_Success(t *testing.T) {
	dir := t.TempDir()
	unlock, err := AcquireLock(dir)
	if err != nil {
		t.Fatalf("AcquireLock error: %v", err)
	}
	defer unlock()
}

func TestAcquireLock_SecondInstance(t *testing.T) {
	dir := t.TempDir()
	unlock, err := AcquireLock(dir)
	if err != nil {
		t.Fatalf("first AcquireLock error: %v", err)
	}
	defer unlock()

	_, err2 := AcquireLock(dir)
	if !errors.Is(err2, ErrJaEmExecucao) {
		t.Errorf("second instance: got %v, want ErrJaEmExecucao", err2)
	}
}

func TestAcquireLock_AfterUnlock(t *testing.T) {
	dir := t.TempDir()
	unlock, err := AcquireLock(dir)
	if err != nil {
		t.Fatalf("first AcquireLock error: %v", err)
	}
	unlock()

	// should succeed after unlock
	unlock2, err := AcquireLock(dir)
	if err != nil {
		t.Fatalf("re-acquire error: %v", err)
	}
	defer unlock2()
}
