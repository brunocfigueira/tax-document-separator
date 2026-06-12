package httpadapter

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestHealthCheck_UP(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/actuator/health" {
			t.Errorf("unexpected path %s", r.URL.Path)
		}
		w.Header().Set("Content-Type", "application/json")
		json.NewEncoder(w).Encode(map[string]string{"status": "UP"})
	}))
	defer srv.Close()

	err := NewHealthClientWithURL(srv.URL).Check(context.Background())
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
}

func TestHealthCheck_DOWN(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		json.NewEncoder(w).Encode(map[string]string{"status": "DOWN"})
	}))
	defer srv.Close()

	err := NewHealthClientWithURL(srv.URL).Check(context.Background())
	if err == nil {
		t.Fatal("expected error for DOWN status")
	}
}

func TestHealthCheck_503(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusServiceUnavailable)
	}))
	defer srv.Close()

	err := NewHealthClientWithURL(srv.URL).Check(context.Background())
	if err == nil {
		t.Fatal("expected error for 503")
	}
	var e *ErrSeparatorIndisponivel
	if !errorAs(err, &e) {
		t.Errorf("want *ErrSeparatorIndisponivel, got %T: %v", err, err)
	}
}

func TestHealthCheck_ConnectionRefused(t *testing.T) {
	// port 1 is reserved and will refuse connection
	err := NewHealthClientWithURL("http://localhost:1").Check(context.Background())
	if err == nil {
		t.Fatal("expected connection error")
	}
}

func TestHealthCheck_ActuatorNotFound_FallbackOK(t *testing.T) {
	// Simulates backend without /actuator/health (DT-02): actuator → 404, fallback → any HTTP response = UP.
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/actuator/health" {
			w.WriteHeader(http.StatusNotFound)
			return
		}
		// fallback /api/v1/separation → any response means UP
		w.WriteHeader(http.StatusMethodNotAllowed)
	}))
	defer srv.Close()

	err := NewHealthClientWithURL(srv.URL).Check(context.Background())
	if err != nil {
		t.Fatalf("expected nil when actuator absent but fallback reachable, got: %v", err)
	}
}

func TestHealthCheck_ActuatorNotFound_FallbackDown(t *testing.T) {
	// Actuator 404, fallback also unreachable (server closes immediately).
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusNotFound)
	}))
	// Close server so fallback also fails with connection error.
	srv.Close()

	err := NewHealthClientWithURL(srv.URL).Check(context.Background())
	if err == nil {
		t.Fatal("expected error when both actuator and fallback unreachable")
	}
}

func TestHealthCheck_InvalidJSON(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Write([]byte("not-json{{{"))
	}))
	defer srv.Close()

	err := NewHealthClientWithURL(srv.URL).Check(context.Background())
	if err == nil {
		t.Fatal("expected error for invalid JSON body")
	}
}

func TestErrSeparatorIndisponivel_ErrorAndUnwrap(t *testing.T) {
	inner := errors.New("causa")
	e := &ErrSeparatorIndisponivel{URL: "http://host:8282", Err: inner}

	msg := e.Error()
	if msg == "" {
		t.Error("Error() returned empty string")
	}
	if !errors.Is(e, inner) {
		t.Error("Unwrap() did not expose inner error via errors.Is")
	}
}

func TestNewHealthClient_UsesEnv(t *testing.T) {
	t.Setenv("SEPARATOR_API_URL", "http://custom-host:9999")
	c := NewHealthClient()
	if c.baseURL != "http://custom-host:9999" {
		t.Errorf("baseURL = %q, want http://custom-host:9999", c.baseURL)
	}
}

// errorAs is errors.As without importing errors (avoid cycle in test package).
func errorAs(err error, target interface{}) bool {
	if err == nil {
		return false
	}
	if t, ok := target.(**ErrSeparatorIndisponivel); ok {
		if e, ok2 := err.(*ErrSeparatorIndisponivel); ok2 {
			*t = e
			return true
		}
	}
	return false
}
