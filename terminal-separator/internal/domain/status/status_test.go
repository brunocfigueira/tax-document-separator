package status

import (
	"encoding/json"
	"testing"
	"time"
)

func TestStatusCode_Description(t *testing.T) {
	cases := map[StatusCode]string{
		StatusRunning:  "Em processamento",
		StatusAnalysis: "Inferindo NFS-e",
		StatusDone:     "Concluído",
		StatusError:    "Erro",
	}
	for code, want := range cases {
		if got := code.Description(); got != want {
			t.Errorf("StatusCode(%q).Description() = %q, want %q", code, got, want)
		}
	}
}

func TestStatusResponse_InferenceAt_Nullable(t *testing.T) {
	// absent field → nil pointer
	jsonNoField := `{"prefix":"X","status":"D","message":"ok"}`
	var s1 StatusResponse
	if err := json.Unmarshal([]byte(jsonNoField), &s1); err != nil {
		t.Fatalf("unmarshal error: %v", err)
	}
	if s1.InferenceAt != nil {
		t.Error("InferenceAt should be nil when absent")
	}

	// null → nil pointer
	jsonNull := `{"prefix":"X","status":"D","message":"ok","inferenceStartedAt":null}`
	var s2 StatusResponse
	if err := json.Unmarshal([]byte(jsonNull), &s2); err != nil {
		t.Fatalf("unmarshal error: %v", err)
	}
	if s2.InferenceAt != nil {
		t.Error("InferenceAt should be nil when null")
	}

	// value → non-nil pointer
	ts := `"2026-05-29T15:10:00Z"`
	jsonVal := `{"prefix":"X","status":"D","message":"ok","inferenceStartedAt":` + ts + `}`
	var s3 StatusResponse
	if err := json.Unmarshal([]byte(jsonVal), &s3); err != nil {
		t.Fatalf("unmarshal error: %v", err)
	}
	if s3.InferenceAt == nil {
		t.Error("InferenceAt should be non-nil when value present")
	}
	expected := time.Date(2026, 5, 29, 15, 10, 0, 0, time.UTC)
	if !s3.InferenceAt.Equal(expected) {
		t.Errorf("InferenceAt = %v, want %v", s3.InferenceAt, expected)
	}
}

func TestStatusResponse_IsDoneOrError(t *testing.T) {
	cases := []struct {
		status StatusCode
		want   bool
	}{
		{StatusDone, true},
		{StatusError, true},
		{StatusRunning, false},
		{StatusAnalysis, false},
	}
	for _, c := range cases {
		s := StatusResponse{Status: c.status}
		if got := s.IsDoneOrError(); got != c.want {
			t.Errorf("IsDoneOrError(%s) = %v, want %v", c.status, got, c.want)
		}
	}
}
