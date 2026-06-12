package estimator

import (
	"testing"
	"time"
)

func TestEstimateFromSample(t *testing.T) {
	tests := []struct {
		name     string
		total    int
		sample   int
		duration time.Duration
		want     time.Duration
	}{
		{"normal case", 1000, 20, 10 * time.Second, 500 * time.Second},
		{"zero sample", 1000, 0, 10 * time.Second, 0},
		{"zero duration", 1000, 20, 0, 0},
		{"zero total", 0, 20, 10 * time.Second, 0},
		{"sample equals total", 100, 100, 60 * time.Second, 60 * time.Second},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			got := EstimateFromSample(tt.total, tt.sample, tt.duration)
			if got != tt.want {
				t.Errorf("EstimateFromSample() = %v, want %v", got, tt.want)
			}
		})
	}
}

func TestFormatETA(t *testing.T) {
	tests := []struct {
		d    time.Duration
		want string
	}{
		{0, "desconhecido"},
		{-1, "desconhecido"},
		{30 * time.Second, "< 1 min"},
		{90 * time.Second, "1m 30s"},
		{3*time.Hour + 20*time.Minute, "3h 20m"},
		{5 * time.Minute, "5m 0s"},
	}
	for _, tt := range tests {
		got := FormatETA(tt.d)
		if got != tt.want {
			t.Errorf("FormatETA(%v) = %q, want %q", tt.d, got, tt.want)
		}
	}
}

func TestUpdateETA(t *testing.T) {
	prev := 10 * time.Second
	curr := 20 * time.Second
	updated := UpdateETA(prev, curr, 0.3)
	// 0.3*20s + 0.7*10s = 6s + 7s = 13s
	expected := 13 * time.Second
	if updated != expected {
		t.Errorf("UpdateETA = %v, want %v", updated, expected)
	}

	// zero previous → return current
	if UpdateETA(0, curr, 0.3) != curr {
		t.Error("zero previous should return current")
	}
}

func TestFormatETALine(t *testing.T) {
	got := FormatETALine(12453, 8*time.Minute+30*time.Second)
	want := "Estimativa: 12.453 arquivos | ~8m 30s"
	if got != want {
		t.Errorf("FormatETALine() = %q, want %q", got, want)
	}
}
