package usecase_test

import (
	"context"
	"errors"
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/status"
	"github.com/sankhya/terminal-separator/internal/usecase"
)

// fullFakeAPI satisfies ports.SeparatorAPI for status tests.
type fullFakeAPI struct {
	statusResp     *status.StatusResponse
	statusErr      error
	totalizersResp *status.TotalizersResponse
	totalizersErr  error
	deleteErr      error
	started        []string
	startErr       error
}

func (f *fullFakeAPI) StartSeparation(_ context.Context, prefix string) error {
	f.started = append(f.started, prefix)
	return f.startErr
}
func (f *fullFakeAPI) GetStatus(_ context.Context, _ string) (*status.StatusResponse, error) {
	return f.statusResp, f.statusErr
}
func (f *fullFakeAPI) GetTotalizers(_ context.Context, _ string) (*status.TotalizersResponse, error) {
	return f.totalizersResp, f.totalizersErr
}
func (f *fullFakeAPI) DeleteSeparation(_ context.Context, _ string) error { return f.deleteErr }

func statusDeps(api *fullFakeAPI) usecase.AcompanharStatusDeps {
	return usecase.AcompanharStatusDeps{API: api}
}

// T08-1: status R → result has Status, no Totalizers.
func TestAcompanharStatus_Running(t *testing.T) {
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusRunning, Message: "em andamento"}}
	res, err := usecase.AcompanharStatus(context.Background(), "ABC", statusDeps(api))
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.Status.Status != status.StatusRunning {
		t.Errorf("want R, got %v", res.Status.Status)
	}
	if res.Totalizers != nil {
		t.Error("Totalizers should be nil for status R")
	}
}

// T08-2: status D → result has both Status and Totalizers.
func TestAcompanharStatus_Done(t *testing.T) {
	tot := &status.TotalizersResponse{Entries: []status.TotalizerEntry{{XmlType: "NFe", Count: 42}}}
	api := &fullFakeAPI{
		statusResp:     &status.StatusResponse{Status: status.StatusDone},
		totalizersResp: tot,
	}
	res, err := usecase.AcompanharStatus(context.Background(), "ABC", statusDeps(api))
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.Totalizers == nil {
		t.Fatal("Totalizers should be non-nil for status D")
	}
	if len(res.Totalizers.Entries) != 1 || res.Totalizers.Entries[0].Count != 42 {
		t.Errorf("unexpected totalizers: %+v", res.Totalizers)
	}
}

// T08-3: status A → no Totalizers.
func TestAcompanharStatus_Analysis(t *testing.T) {
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusAnalysis}}
	res, err := usecase.AcompanharStatus(context.Background(), "ABC", statusDeps(api))
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.Totalizers != nil {
		t.Error("Totalizers should be nil for status A")
	}
}

// T08-4: status E → no Totalizers.
func TestAcompanharStatus_Error(t *testing.T) {
	api := &fullFakeAPI{statusResp: &status.StatusResponse{Status: status.StatusError}}
	res, err := usecase.AcompanharStatus(context.Background(), "ABC", statusDeps(api))
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if res.Totalizers != nil {
		t.Error("Totalizers should be nil for status E")
	}
}

// T08-5: GetStatus returns 404-style error → propagated.
func TestAcompanharStatus_NotFound(t *testing.T) {
	sentinel := errors.New("prefixo não encontrado")
	api := &fullFakeAPI{statusErr: sentinel}
	_, err := usecase.AcompanharStatus(context.Background(), "MISSING", statusDeps(api))
	if !errors.Is(err, sentinel) {
		t.Errorf("want sentinel error, got: %v", err)
	}
}

// T08-6: empty prefix → error before API call.
func TestAcompanharStatus_EmptyPrefix(t *testing.T) {
	api := &fullFakeAPI{}
	_, err := usecase.AcompanharStatus(context.Background(), "", statusDeps(api))
	if err == nil {
		t.Fatal("expected error for empty prefix")
	}
}

// T08-7: GetTotalizers fails when status D → error propagated.
func TestAcompanharStatus_TotalizersFail(t *testing.T) {
	api := &fullFakeAPI{
		statusResp:    &status.StatusResponse{Status: status.StatusDone},
		totalizersErr: errors.New("totalizers unavailable"),
	}
	_, err := usecase.AcompanharStatus(context.Background(), "ABC", statusDeps(api))
	if err == nil {
		t.Fatal("expected error from GetTotalizers")
	}
}
