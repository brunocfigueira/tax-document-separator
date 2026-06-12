package signal

import (
	"bufio"
	"context"
	"fmt"
	"os"
	"os/signal"
	"strings"
	"syscall"
)

// ConfirmFunc is called when Ctrl+C is pressed; it should show S/N confirmation.
// Return true to confirm cancellation, false to continue.
type ConfirmFunc func() bool

// defaultConfirm shows an S/N dialog on stderr and reads from stdin.
func defaultConfirm() bool {
	fmt.Fprintln(os.Stderr, "")
	fmt.Fprintln(os.Stderr, "----------------------------------------------------------------")
	fmt.Fprintln(os.Stderr, "[!] Cancelamento solicitado")
	fmt.Fprintln(os.Stderr, "    Deseja interromper a operação?")
	fmt.Fprintln(os.Stderr, "    Arquivos já enviados permanecem no servidor.")
	fmt.Fprintln(os.Stderr, "")
	fmt.Fprint(os.Stderr, "    [S] Sim, cancelar    [N] Não, continuar: ")

	reader := bufio.NewReader(os.Stdin)
	line, _ := reader.ReadString('\n')
	answer := strings.TrimSpace(strings.ToUpper(line))
	return answer == "S"
}

// NewCancelContext returns a context that is cancelled when the user confirms cancellation.
// The cancel signal is captured from SIGINT/SIGTERM.
// confirmFn may be nil to use the default S/N dialog.
func NewCancelContext(parent context.Context, confirmFn ConfirmFunc) (context.Context, context.CancelFunc) {
	if confirmFn == nil {
		confirmFn = defaultConfirm
	}

	ctx, cancel := context.WithCancel(parent)
	sigCh := make(chan os.Signal, 1)
	signal.Notify(sigCh, os.Interrupt, syscall.SIGTERM)

	go func() {
		defer signal.Stop(sigCh)
		for {
			select {
			case <-sigCh:
				if confirmFn() {
					cancel()
					return
				}
				// user chose N — keep listening
			case <-ctx.Done():
				return
			}
		}
	}()

	return ctx, cancel
}
