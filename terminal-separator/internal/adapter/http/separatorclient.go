package httpadapter

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"time"

	"github.com/sankhya/terminal-separator/internal/domain/status"
)

const defaultAPIURL = "http://localhost:8282"

var (
	// ErrSeparacaoAtiva is returned on HTTP 409 — job already running for prefix.
	ErrSeparacaoAtiva = errors.New("separação já em andamento para este prefixo")
	// ErrPrefixoNaoEncontrado is returned on HTTP 404.
	ErrPrefixoNaoEncontrado = errors.New("prefixo não encontrado")
	// ErrSeparatorInterno is returned on HTTP 5xx.
	ErrSeparatorInterno = errors.New("erro interno do serviço SEPARATOR")
)

// Client implements ports.SeparatorAPI via HTTP REST.
type Client struct {
	baseURL    string
	httpClient *http.Client
}

// NewClient reads SEPARATOR_API_URL env (default http://localhost:8282).
func NewClient() *Client {
	return NewClientWithURL(apiBaseURL())
}

// NewClientWithURL creates a Client with an explicit base URL (useful in tests).
func NewClientWithURL(baseURL string) *Client {
	return &Client{
		baseURL:    baseURL,
		httpClient: &http.Client{Timeout: 10 * time.Second},
	}
}

func apiBaseURL() string {
	if u := os.Getenv("SEPARATOR_API_URL"); u != "" {
		return u
	}
	return defaultAPIURL
}

type separationRequest struct {
	Prefix string `json:"prefix"`
}

type apiErrorResponse struct {
	Message string `json:"message"`
	Error   string `json:"error"`
	Status  int    `json:"status"`
}

// StartSeparation posts {prefix} to /api/v1/separation.
func (c *Client) StartSeparation(ctx context.Context, prefix string) error {
	body, _ := json.Marshal(separationRequest{Prefix: prefix})
	req, err := http.NewRequestWithContext(ctx, http.MethodPost,
		c.baseURL+"/api/v1/separation", bytes.NewReader(body))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")

	resp, err := c.httpClient.Do(req)
	if err != nil {
		return fmt.Errorf("SEPARATOR indisponível: %w", err)
	}
	defer resp.Body.Close()

	switch resp.StatusCode {
	case http.StatusOK, http.StatusCreated, http.StatusAccepted:
		msg := readMessage(resp.Body)
		return &ErrEnvioInfo{Message: msg, HTTPStatus: resp.StatusCode}
	case http.StatusConflict:
		msg := readMessage(resp.Body)
		if msg != "" {
			return fmt.Errorf("%w: %s", ErrSeparacaoAtiva, msg)
		}
		return ErrSeparacaoAtiva
	case http.StatusNotFound:
		return ErrPrefixoNaoEncontrado
	default:
		return fmt.Errorf("%w (HTTP %d): %s", ErrSeparatorInterno, resp.StatusCode, readMessage(resp.Body))
	}
}

// ErrEnvioInfo is returned when POST /api/v1/separation responds with 2xx,
// carrying the informational message from the JSON body.
type ErrEnvioInfo struct {
	Message    string
	HTTPStatus int
}

func (e *ErrEnvioInfo) Error() string { return e.Message }

// GetStatus calls GET /api/v1/separation/{prefix}/status.
func (c *Client) GetStatus(ctx context.Context, prefix string) (*status.StatusResponse, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		c.baseURL+"/api/v1/separation/"+prefix+"/status", nil)
	if err != nil {
		return nil, err
	}

	resp, err := c.httpClient.Do(req)
	if err != nil {
		return nil, fmt.Errorf("SEPARATOR indisponível: %w", err)
	}
	defer resp.Body.Close()

	switch resp.StatusCode {
	case http.StatusNotFound:
		return nil, ErrPrefixoNaoEncontrado
	case http.StatusOK:
		// ok
	default:
		return nil, fmt.Errorf("%w (HTTP %d): %s", ErrSeparatorInterno, resp.StatusCode, readMessage(resp.Body))
	}

	var s status.StatusResponse
	if err := json.NewDecoder(resp.Body).Decode(&s); err != nil {
		return nil, fmt.Errorf("resposta inválida do SEPARATOR: %w", err)
	}
	return &s, nil
}

// GetTotalizers calls GET /api/v1/separation/{prefix}/totalizers.
func (c *Client) GetTotalizers(ctx context.Context, prefix string) (*status.TotalizersResponse, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet,
		c.baseURL+"/api/v1/separation/"+prefix+"/totalizers", nil)
	if err != nil {
		return nil, err
	}

	resp, err := c.httpClient.Do(req)
	if err != nil {
		return nil, fmt.Errorf("SEPARATOR indisponível: %w", err)
	}
	defer resp.Body.Close()

	switch resp.StatusCode {
	case http.StatusNotFound:
		return nil, ErrPrefixoNaoEncontrado
	case http.StatusOK:
		// ok
	default:
		return nil, fmt.Errorf("%w (HTTP %d): %s", ErrSeparatorInterno, resp.StatusCode, readMessage(resp.Body))
	}

	var t status.TotalizersResponse
	if err := json.NewDecoder(resp.Body).Decode(&t); err != nil {
		return nil, fmt.Errorf("resposta inválida do SEPARATOR: %w", err)
	}
	return &t, nil
}

// DeleteSeparation calls DELETE /api/v1/separation/{prefix}.
// On HTTP 200/409 returns ErrExclusaoInfo carrying the "message" field from the JSON body.
func (c *Client) DeleteSeparation(ctx context.Context, prefix string) error {
	req, err := http.NewRequestWithContext(ctx, http.MethodDelete,
		c.baseURL+"/api/v1/separation/"+prefix, nil)
	if err != nil {
		return err
	}

	resp, err := c.httpClient.Do(req)
	if err != nil {
		return fmt.Errorf("SEPARATOR indisponível: %w", err)
	}
	defer resp.Body.Close()

	switch resp.StatusCode {
	case http.StatusOK, http.StatusAccepted, http.StatusConflict:
		msg := readMessage(resp.Body)
		return &ErrExclusaoInfo{Message: msg, HTTPStatus: resp.StatusCode}
	case http.StatusNoContent:
		return nil
	case http.StatusNotFound:
		return ErrPrefixoNaoEncontrado
	default:
		return fmt.Errorf("%w (HTTP %d): %s", ErrSeparatorInterno, resp.StatusCode, readMessage(resp.Body))
	}
}

// ErrExclusaoInfo is returned when DELETE responds with 200 or 409,
// carrying the informational message from the JSON body.
type ErrExclusaoInfo struct {
	Message    string
	HTTPStatus int
}

func (e *ErrExclusaoInfo) Error() string { return e.Message }

// readMessage tries to extract a "message" field from a JSON body, or returns raw text.
func readMessage(body io.Reader) string {
	data, err := io.ReadAll(io.LimitReader(body, 4096))
	if err != nil || len(data) == 0 {
		return ""
	}
	var e apiErrorResponse
	if json.Unmarshal(data, &e) == nil && e.Message != "" {
		return e.Message
	}
	return string(data)
}
