package status

import "time"

// StatusCode represents the lifecycle states of a separation job.
type StatusCode string

const (
	StatusRunning  StatusCode = "R" // Phase 1 running
	StatusAnalysis StatusCode = "A" // Phase 2 NFS-e inference running
	StatusDone     StatusCode = "D" // Completed successfully
	StatusError    StatusCode = "E" // Finished with error
)

// Description returns a human-readable PT-BR label for the status code.
func (s StatusCode) Description() string {
	switch s {
	case StatusRunning:
		return "Em processamento"
	case StatusAnalysis:
		return "Inferindo NFS-e"
	case StatusDone:
		return "Concluído"
	case StatusError:
		return "Erro"
	default:
		return string(s)
	}
}

// String formats status as "X - Descrição".
func (s StatusCode) String() string {
	return string(s) + " - " + s.Description()
}

// StatusResponse maps the GET /api/v1/separation/{prefix}/status response.
type StatusResponse struct {
	Prefix      string     `json:"prefix"`
	Status      StatusCode `json:"status"`
	Message     string     `json:"message"`
	TotalFiles  *int64     `json:"totalFiles"`
	TimeSpent   *int64     `json:"timeSpent"` // milliseconds
	CreatedAt   *time.Time `json:"createdAt"`
	UpdatedAt   *time.Time `json:"updatedAt"`
	InferenceAt *time.Time `json:"inferenceStartedAt"` // nullable — absent when Phase 2 not started
}

// IsDoneOrError returns true when the job has reached a terminal state.
func (s StatusResponse) IsDoneOrError() bool {
	return s.Status == StatusDone || s.Status == StatusError
}

// TotalizerEntry maps one row of GET /api/v1/separation/{prefix}/totalizers.
type TotalizerEntry struct {
	XmlType string `json:"xmlType"`
	Count   int64  `json:"total"`
}

// TotalizersResponse wraps the totalizers list.
type TotalizersResponse struct {
	Entries []TotalizerEntry `json:"content"`
}
