package httpadapter

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"time"
)

// ErrSeparatorIndisponivel is returned when the health check fails.
type ErrSeparatorIndisponivel struct {
	URL string
	Err error
}

func (e *ErrSeparatorIndisponivel) Error() string {
	return fmt.Sprintf("serviço SEPARATOR indisponível em %s: %v", e.URL, e.Err)
}

func (e *ErrSeparatorIndisponivel) Unwrap() error { return e.Err }

// HealthClient implements ports.HealthChecker for the separator backend.
type HealthClient struct {
	baseURL    string
	httpClient *http.Client
}

// NewHealthClient reads SEPARATOR_API_URL env (default http://localhost:8282).
func NewHealthClient() *HealthClient {
	return NewHealthClientWithURL(apiBaseURL())
}

// NewHealthClientWithURL creates a HealthClient with an explicit URL (for tests).
func NewHealthClientWithURL(baseURL string) *HealthClient {
	return &HealthClient{
		baseURL:    baseURL,
		httpClient: &http.Client{Timeout: 3 * time.Second},
	}
}

type healthResponse struct {
	Status string `json:"status"`
}

// Check returns nil if the separator backend is reachable.
// Tries GET /actuator/health first (Spring Boot Actuator).
// If actuator returns 404 (not configured), falls back to probing
// GET /api/v1/separation — any HTTP response means the server is up.
// Any other actuator error (connection refused, DOWN status, 5xx) is fatal.
func (h *HealthClient) Check(ctx context.Context) error {
	actuatorErr := h.checkActuator(ctx)
	if actuatorErr == nil {
		return nil
	}
	// Only use fallback when actuator endpoint is absent (404).
	if isNotFound(actuatorErr) {
		return h.checkFallback(ctx)
	}
	return &ErrSeparatorIndisponivel{URL: h.baseURL, Err: actuatorErr}
}

func (h *HealthClient) checkActuator(ctx context.Context) error {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		h.baseURL+"/actuator/health", nil)
	if err != nil {
		return err
	}
	resp, err := h.httpClient.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()

	if resp.StatusCode == http.StatusNotFound {
		return errActuatorNotFound
	}
	if resp.StatusCode != http.StatusOK {
		return fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	var body healthResponse
	if err := json.NewDecoder(resp.Body).Decode(&body); err != nil {
		return errors.New("resposta inválida")
	}
	if body.Status != "UP" {
		return fmt.Errorf("status: %s", body.Status)
	}
	return nil
}

var errActuatorNotFound = errors.New("actuator not found")

func isNotFound(err error) bool { return errors.Is(err, errActuatorNotFound) }

// checkFallback probes /api/v1/separation — any HTTP response (even 4xx/5xx)
// means the server is reachable. Only a connection error means DOWN.
func (h *HealthClient) checkFallback(ctx context.Context) error {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		h.baseURL+"/api/v1/separation", nil)
	if err != nil {
		return &ErrSeparatorIndisponivel{URL: h.baseURL, Err: err}
	}
	resp, err := h.httpClient.Do(req)
	if err != nil {
		return &ErrSeparatorIndisponivel{URL: h.baseURL, Err: err}
	}
	resp.Body.Close()
	return nil
}
