package statusscreen

import (
	"fmt"
	"io"
	"time"

	"github.com/sankhya/terminal-separator/internal/domain/status"
	"github.com/sankhya/terminal-separator/internal/tui/components"
	"github.com/sankhya/terminal-separator/internal/usecase"
)

// RenderStatus writes the status result to w.
// Two tables when status D; one table otherwise.
func RenderStatus(w io.Writer, res *usecase.StatusResult) {
	sr := res.Status

	statusRows := buildStatusRows(sr)

	if sr.Status == status.StatusDone && res.Totalizers != nil && len(res.Totalizers.Entries) > 0 {
		totRows := make([][]string, len(res.Totalizers.Entries))
		for i, e := range res.Totalizers.Entries {
			totRows[i] = []string{e.XmlType, fmt.Sprintf("%d", e.Count)}
		}
		components.RenderTable(w, "Status", []string{"Campo", "Valor"}, statusRows)
		fmt.Fprintln(w)
		components.RenderTable(w, "Totalizadores", []string{"Tipo Arquivo", "Qtd"}, totRows)
	} else {
		components.RenderTable(w, "Status", []string{"Campo", "Valor"}, statusRows)
		fmt.Fprintf(w, "\nSituação: %s\n", sr.Status.String())
	}
}

func buildStatusRows(sr *status.StatusResponse) [][]string {
	rows := [][]string{
		{"Status", sr.Status.String()},
		{"Mensagem", sr.Message},
	}
	if sr.TotalFiles != nil {
		rows = append(rows, []string{"Total Arquivos", fmt.Sprintf("%d", *sr.TotalFiles)})
	}
	if sr.TimeSpent != nil {
		d := time.Duration(*sr.TimeSpent) * time.Millisecond
		rows = append(rows, []string{"Tempo Gasto", d.Round(time.Second).String()})
	}
	if sr.CreatedAt != nil {
		rows = append(rows, []string{"Início", sr.CreatedAt.Format("2006-01-02 15:04:05")})
	}
	if sr.UpdatedAt != nil {
		rows = append(rows, []string{"Última Atualização", sr.UpdatedAt.Format("2006-01-02 15:04:05")})
	}
	if sr.InferenceAt != nil {
		rows = append(rows, []string{"Inferência Iniciada", sr.InferenceAt.Format("2006-01-02 15:04:05")})
	}
	return rows
}
