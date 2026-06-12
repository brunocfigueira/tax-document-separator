package httpadapter

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/sankhya/terminal-separator/internal/domain/status"
)

func newTestClient(srv *httptest.Server) *Client {
	return NewClientWithURL(srv.URL)
}

func TestStartSeparation_OK(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost || r.URL.Path != "/api/v1/separation" {
			t.Errorf("unexpected %s %s", r.Method, r.URL.Path)
		}
		w.WriteHeader(http.StatusAccepted)
	}))
	defer srv.Close()

	err := newTestClient(srv).StartSeparation(context.Background(), "NFSE")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
}

func TestStartSeparation_409(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusConflict)
		json.NewEncoder(w).Encode(map[string]string{"message": "separação em andamento"})
	}))
	defer srv.Close()

	err := newTestClient(srv).StartSeparation(context.Background(), "NFSE")
	if !errors.Is(err, ErrSeparacaoAtiva) {
		t.Fatalf("want ErrSeparacaoAtiva, got %v", err)
	}
}

func TestGetStatus_OK(t *testing.T) {
	want := status.StatusResponse{
		Prefix:  "NFSE",
		Status:  status.StatusDone,
		Message: "concluído",
	}
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/api/v1/separation/NFSE/status" {
			t.Errorf("unexpected path %s", r.URL.Path)
		}
		w.Header().Set("Content-Type", "application/json")
		json.NewEncoder(w).Encode(want)
	}))
	defer srv.Close()

	got, err := newTestClient(srv).GetStatus(context.Background(), "NFSE")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if got.Status != want.Status {
		t.Errorf("status = %s, want %s", got.Status, want.Status)
	}
}

func TestGetStatus_404(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusNotFound)
	}))
	defer srv.Close()

	_, err := newTestClient(srv).GetStatus(context.Background(), "NOTFOUND")
	if !errors.Is(err, ErrPrefixoNaoEncontrado) {
		t.Fatalf("want ErrPrefixoNaoEncontrado, got %v", err)
	}
}

func TestGetTotalizers_OK(t *testing.T) {
	want := status.TotalizersResponse{
		Entries: []status.TotalizerEntry{
			{XmlType: "nfe", Count: 500},
			{XmlType: "nfse", Count: 200},
		},
	}
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/api/v1/separation/NFSE/totalizers" {
			t.Errorf("unexpected path %s", r.URL.Path)
		}
		w.Header().Set("Content-Type", "application/json")
		json.NewEncoder(w).Encode(want)
	}))
	defer srv.Close()

	got, err := newTestClient(srv).GetTotalizers(context.Background(), "NFSE")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(got.Entries) != 2 {
		t.Errorf("entries = %d, want 2", len(got.Entries))
	}
}

func TestDeleteSeparation_OK(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodDelete {
			t.Errorf("want DELETE, got %s", r.Method)
		}
		w.WriteHeader(http.StatusNoContent)
	}))
	defer srv.Close()

	err := newTestClient(srv).DeleteSeparation(context.Background(), "NFSE")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
}

func TestDeleteSeparation_404(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusNotFound)
	}))
	defer srv.Close()

	err := newTestClient(srv).DeleteSeparation(context.Background(), "NOTFOUND")
	if !errors.Is(err, ErrPrefixoNaoEncontrado) {
		t.Fatalf("want ErrPrefixoNaoEncontrado, got %v", err)
	}
}

func TestDeleteSeparation_5xx(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusInternalServerError)
	}))
	defer srv.Close()

	err := newTestClient(srv).DeleteSeparation(context.Background(), "NFSE")
	if !errors.Is(err, ErrSeparatorInterno) {
		t.Fatalf("want ErrSeparatorInterno, got %v", err)
	}
}

func TestNewClient_UsesEnv(t *testing.T) {
	t.Setenv("SEPARATOR_API_URL", "http://custom:7777")
	c := NewClient()
	if c.baseURL != "http://custom:7777" {
		t.Errorf("baseURL = %q, want http://custom:7777", c.baseURL)
	}
}

func TestNewClient_DefaultURL(t *testing.T) {
	t.Setenv("SEPARATOR_API_URL", "")
	c := NewClient()
	if c.baseURL != defaultAPIURL {
		t.Errorf("baseURL = %q, want %s", c.baseURL, defaultAPIURL)
	}
}

func TestStartSeparation_5xx(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusInternalServerError)
		json.NewEncoder(w).Encode(map[string]string{"message": "falha interna"})
	}))
	defer srv.Close()

	err := newTestClient(srv).StartSeparation(context.Background(), "NFSE")
	if !errors.Is(err, ErrSeparatorInterno) {
		t.Fatalf("want ErrSeparatorInterno, got %v", err)
	}
}

func TestGetStatus_5xx(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusInternalServerError)
	}))
	defer srv.Close()

	_, err := newTestClient(srv).GetStatus(context.Background(), "NFSE")
	if !errors.Is(err, ErrSeparatorInterno) {
		t.Fatalf("want ErrSeparatorInterno, got %v", err)
	}
}

func TestGetTotalizers_404(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusNotFound)
	}))
	defer srv.Close()

	_, err := newTestClient(srv).GetTotalizers(context.Background(), "NOTFOUND")
	if !errors.Is(err, ErrPrefixoNaoEncontrado) {
		t.Fatalf("want ErrPrefixoNaoEncontrado, got %v", err)
	}
}

func TestGetTotalizers_5xx(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusBadGateway)
	}))
	defer srv.Close()

	_, err := newTestClient(srv).GetTotalizers(context.Background(), "NFSE")
	if !errors.Is(err, ErrSeparatorInterno) {
		t.Fatalf("want ErrSeparatorInterno, got %v", err)
	}
}

func TestGetStatus_InvalidJSON(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Write([]byte("{{invalid"))
	}))
	defer srv.Close()

	_, err := newTestClient(srv).GetStatus(context.Background(), "NFSE")
	if err == nil {
		t.Fatal("expected error for invalid JSON")
	}
}

func TestGetTotalizers_InvalidJSON(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Write([]byte("{{invalid"))
	}))
	defer srv.Close()

	_, err := newTestClient(srv).GetTotalizers(context.Background(), "NFSE")
	if err == nil {
		t.Fatal("expected error for invalid JSON")
	}
}

func TestDeleteSeparation_202(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusAccepted)
	}))
	defer srv.Close()

	err := newTestClient(srv).DeleteSeparation(context.Background(), "NFSE")
	if err != nil {
		t.Fatalf("unexpected error for 202: %v", err)
	}
}
