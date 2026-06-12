package estimator

import (
	"fmt"
	"time"
)

// EstimateFromSample extrapolates total duration based on a measured sample.
// Returns 0 if sampleFiles is 0 or sampleDuration is 0.
func EstimateFromSample(totalFiles, sampleFiles int, sampleDuration time.Duration) time.Duration {
	if sampleFiles <= 0 || sampleDuration <= 0 || totalFiles <= 0 {
		return 0
	}
	perFile := sampleDuration / time.Duration(sampleFiles)
	return perFile * time.Duration(totalFiles)
}

// UpdateETA recalculates ETA using exponential moving average.
// alpha in [0,1]: higher alpha → more weight on new measurement.
func UpdateETA(previous, current time.Duration, alpha float64) time.Duration {
	if previous == 0 {
		return current
	}
	updated := alpha*float64(current) + (1-alpha)*float64(previous)
	return time.Duration(updated)
}

// FormatETA returns a human-readable PT-BR ETA string.
func FormatETA(d time.Duration) string {
	if d <= 0 {
		return "desconhecido"
	}
	if d < time.Minute {
		return "< 1 min"
	}
	hours := int(d.Hours())
	mins := int(d.Minutes()) % 60
	secs := int(d.Seconds()) % 60

	if hours > 0 {
		return fmt.Sprintf("%dh %dm", hours, mins)
	}
	if mins > 0 {
		return fmt.Sprintf("%dm %ds", mins, secs)
	}
	return fmt.Sprintf("%ds", secs)
}

// FormatETALine returns a full status line for display.
// e.g. "Estimativa: 12.453 arquivos | ~8m 30s"
func FormatETALine(totalFiles int, eta time.Duration) string {
	return fmt.Sprintf("Estimativa: %s arquivos | ~%s", formatCount(totalFiles), FormatETA(eta))
}

func formatCount(n int) string {
	if n < 1000 {
		return fmt.Sprintf("%d", n)
	}
	return fmt.Sprintf("%d.%03d", n/1000, n%1000)
}
