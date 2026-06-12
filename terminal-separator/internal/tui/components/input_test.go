package components

// Input tests live in the same package (white-box) so they can swap stdin/stdout.

import (
	"bufio"
	"bytes"
	"strings"
	"testing"
)

func withInput(t *testing.T, input string, fn func()) {
	t.Helper()
	origStdin := stdin
	origStdout := stdout

	r := strings.NewReader(input)
	stdin = bufio.NewReader(r)

	var buf bytes.Buffer
	stdout = &nopWriteCloser{&buf}

	defer func() {
		stdin = origStdin
		stdout = origStdout
	}()

	fn()
}

// nopWriteCloser wraps a bytes.Buffer to satisfy io.Writer.
type nopWriteCloser struct{ *bytes.Buffer }

func TestReadLine_Basic(t *testing.T) {
	var got string
	withInput(t, "hello world\n", func() {
		got = ReadLine("prompt: ")
	})
	if got != "hello world" {
		t.Errorf("got %q, want %q", got, "hello world")
	}
}

func TestReadLine_Trimmed(t *testing.T) {
	var got string
	withInput(t, "  spaces  \n", func() {
		got = ReadLine("> ")
	})
	if got != "spaces" {
		t.Errorf("got %q, want %q", got, "spaces")
	}
}

func TestReadInt_Valid(t *testing.T) {
	var got int
	withInput(t, "42\n", func() {
		got = ReadInt("> ", 10)
	})
	if got != 42 {
		t.Errorf("got %d, want 42", got)
	}
}

func TestReadInt_Blank_UsesDefault(t *testing.T) {
	var got int
	withInput(t, "\n", func() {
		got = ReadInt("> ", 99)
	})
	if got != 99 {
		t.Errorf("got %d, want 99 (default)", got)
	}
}

func TestReadInt_Invalid_UsesDefault(t *testing.T) {
	var got int
	withInput(t, "abc\n", func() {
		got = ReadInt("> ", 7)
	})
	if got != 7 {
		t.Errorf("got %d, want 7 (default)", got)
	}
}

func TestReadConfirmSN_Yes(t *testing.T) {
	var got bool
	withInput(t, "S\n", func() {
		got = ReadConfirmSN("Confirmar?")
	})
	if !got {
		t.Error("expected true for S")
	}
}

func TestReadConfirmSN_No(t *testing.T) {
	var got bool
	withInput(t, "N\n", func() {
		got = ReadConfirmSN("Confirmar?")
	})
	if got {
		t.Error("expected false for N")
	}
}

func TestReadConfirmSN_LowerCase(t *testing.T) {
	var got bool
	withInput(t, "s\n", func() {
		got = ReadConfirmSN("Confirmar?")
	})
	if !got {
		t.Error("expected true for lowercase s")
	}
}

func TestReadConfirmSN_RetryThenYes(t *testing.T) {
	var got bool
	// First input invalid, second is S.
	withInput(t, "x\nS\n", func() {
		got = ReadConfirmSN("Confirmar?")
	})
	if !got {
		t.Error("expected true after retry")
	}
}
