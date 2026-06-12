package components

import (
	"bufio"
	"fmt"
	"io"
	"os"
	"strconv"
	"strings"
)

var (
	stdin            = bufio.NewReader(os.Stdin)
	stdout io.Writer = os.Stdout
)

// ReadLine prints prompt and returns the trimmed input line.
func ReadLine(prompt string) string {
	fmt.Fprint(stdout, prompt)
	line, _ := stdin.ReadString('\n')
	return strings.TrimSpace(line)
}

// ReadInt prints prompt and parses an integer; returns defaultVal on blank or invalid input.
func ReadInt(prompt string, defaultVal int) int {
	raw := ReadLine(prompt)
	if raw == "" {
		return defaultVal
	}
	n, err := strconv.Atoi(raw)
	if err != nil {
		return defaultVal
	}
	return n
}

// ReadConfirmSN prints prompt and returns true for S/s, false for N/n.
// Re-prompts until a valid answer is given.
func ReadConfirmSN(prompt string) bool {
	for {
		raw := ReadLine(prompt + " (S/N): ")
		switch strings.ToUpper(raw) {
		case "S":
			return true
		case "N":
			return false
		}
	}
}
