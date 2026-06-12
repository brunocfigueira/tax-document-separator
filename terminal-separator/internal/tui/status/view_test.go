package statusscreen_test

import (
	"bytes"
	"strings"
	"testing"
	"time"

	"github.com/sankhya/terminal-separator/internal/domain/status"
	statusscreen "github.com/sankhya/terminal-separator/internal/tui/status"
	"github.com/sankhya/terminal-separator/internal/usecase"
)

func TestRenderStatus_Running(t *testing.T) {
	res := &usecase.StatusResult{
		Status: &status.StatusResponse{
			Status:  status.StatusRunning,
			Message: "processando",
		},
	}
	var buf bytes.Buffer
	statusscreen.RenderStatus(&buf, res)
	out := buf.String()
	if !strings.Contains(out, "Em processamento") {
		t.Errorf("expected status description in output:\n%s", out)
	}
	if !strings.Contains(out, "processando") {
		t.Errorf("expected message in output:\n%s", out)
	}
}

func TestRenderStatus_Done_TwoTables(t *testing.T) {
	total := int64(100)
	res := &usecase.StatusResult{
		Status: &status.StatusResponse{
			Status:     status.StatusDone,
			TotalFiles: &total,
		},
		Totalizers: &status.TotalizersResponse{
			Entries: []status.TotalizerEntry{
				{XmlType: "NFe", Count: 80},
				{XmlType: "NFS-e", Count: 20},
			},
		},
	}
	var buf bytes.Buffer
	statusscreen.RenderStatus(&buf, res)
	out := buf.String()
	if !strings.Contains(out, "Totalizadores") {
		t.Errorf("expected Totalizadores table:\n%s", out)
	}
	if !strings.Contains(out, "NFe") || !strings.Contains(out, "NFS-e") {
		t.Errorf("expected totalizer entries:\n%s", out)
	}
	if !strings.Contains(out, "80") || !strings.Contains(out, "20") {
		t.Errorf("expected counts:\n%s", out)
	}
}

func TestRenderStatus_Done_NoTotalizers(t *testing.T) {
	res := &usecase.StatusResult{
		Status: &status.StatusResponse{Status: status.StatusDone},
	}
	var buf bytes.Buffer
	statusscreen.RenderStatus(&buf, res)
	// No panic — just renders single table.
	if buf.Len() == 0 {
		t.Error("expected non-empty output")
	}
}

func TestRenderStatus_WithDates(t *testing.T) {
	now := time.Now()
	res := &usecase.StatusResult{
		Status: &status.StatusResponse{
			Status:    status.StatusAnalysis,
			CreatedAt: &now,
			UpdatedAt: &now,
		},
	}
	var buf bytes.Buffer
	statusscreen.RenderStatus(&buf, res)
	out := buf.String()
	if !strings.Contains(out, "Início") {
		t.Errorf("expected Início in output:\n%s", out)
	}
	if !strings.Contains(out, "Última Atualização") {
		t.Errorf("expected Última Atualização in output:\n%s", out)
	}
}

func TestRenderStatus_Error(t *testing.T) {
	res := &usecase.StatusResult{
		Status: &status.StatusResponse{
			Status:  status.StatusError,
			Message: "falha na separação",
		},
	}
	var buf bytes.Buffer
	statusscreen.RenderStatus(&buf, res)
	out := buf.String()
	if !strings.Contains(out, "falha na separação") {
		t.Errorf("expected message in output:\n%s", out)
	}
}
