package components_test

import (
	"bytes"
	"strings"
	"testing"

	"github.com/sankhya/terminal-separator/internal/tui/components"
)

// captureTable calls PrintTable via the exported path but redirects to a buffer
// using the internal printTableTo indirectly — we test the exported API by
// replacing stdout temporarily.
// Since that is OS-level state, we instead export a testable variant.
// For simplicity: test via RenderTable / RenderTwoTables which write to an io.Writer.

// RenderTable and RenderTwoTables are test-visible wrappers added below in export_test.go.

func TestRenderTable_Headers(t *testing.T) {
	var buf bytes.Buffer
	components.RenderTable(&buf, "Título", []string{"Col A", "Col B"}, [][]string{
		{"val1", "val2"},
	})
	out := buf.String()
	if !strings.Contains(out, "Col A") {
		t.Errorf("output missing header Col A:\n%s", out)
	}
	if !strings.Contains(out, "Col B") {
		t.Errorf("output missing header Col B:\n%s", out)
	}
}

func TestRenderTable_Rows(t *testing.T) {
	var buf bytes.Buffer
	components.RenderTable(&buf, "T", []string{"X"}, [][]string{
		{"alpha"},
		{"beta"},
	})
	out := buf.String()
	if !strings.Contains(out, "alpha") || !strings.Contains(out, "beta") {
		t.Errorf("output missing rows:\n%s", out)
	}
}

func TestRenderTable_Title(t *testing.T) {
	var buf bytes.Buffer
	components.RenderTable(&buf, "Meu Título", []string{"H"}, nil)
	if !strings.Contains(buf.String(), "Meu Título") {
		t.Errorf("output missing title:\n%s", buf.String())
	}
}

func TestRenderTwoTables_BothPresent(t *testing.T) {
	var buf bytes.Buffer
	t1 := components.TableData{Title: "Tabela 1", Headers: []string{"A"}, Rows: [][]string{{"x"}}}
	t2 := components.TableData{Title: "Tabela 2", Headers: []string{"B"}, Rows: [][]string{{"y"}}}
	components.RenderTwoTables(&buf, t1, t2)
	out := buf.String()
	if !strings.Contains(out, "Tabela 1") || !strings.Contains(out, "Tabela 2") {
		t.Errorf("output missing one of the tables:\n%s", out)
	}
	if !strings.Contains(out, "x") || !strings.Contains(out, "y") {
		t.Errorf("output missing row data:\n%s", out)
	}
}

func TestRenderTable_EmptyRows(t *testing.T) {
	var buf bytes.Buffer
	components.RenderTable(&buf, "T", []string{"H"}, nil)
	if buf.Len() == 0 {
		t.Error("output should not be empty even with no rows")
	}
}

func TestRenderTable_LongCell(t *testing.T) {
	long := strings.Repeat("x", 200)
	var buf bytes.Buffer
	components.RenderTable(&buf, "T", []string{"Msg"}, [][]string{{long}})
	out := buf.String()
	if !strings.Contains(out, long) {
		t.Error("long cell was truncated")
	}
}
