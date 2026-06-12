//go:build windows

package clear

import (
	"fmt"
	"os"
	"os/exec"

	"golang.org/x/sys/windows"
)

// Screen clears the terminal on Windows.
// Tries to enable VirtualTerminalProcessing for ANSI codes first.
// Falls back to `cmd /c cls` for CMD environments that don't support VT.
func Screen() {
	if enableVT() {
		fmt.Fprint(os.Stdout, "\033[H\033[2J\033[3J")
		return
	}
	cmd := exec.Command("cmd", "/c", "cls")
	cmd.Stdout = os.Stdout
	_ = cmd.Run()
}

func enableVT() bool {
	handle := windows.Handle(os.Stdout.Fd())
	var mode uint32
	if err := windows.GetConsoleMode(handle, &mode); err != nil {
		return false
	}
	const vtFlag = windows.ENABLE_VIRTUAL_TERMINAL_PROCESSING
	if mode&vtFlag != 0 {
		return true
	}
	return windows.SetConsoleMode(handle, mode|vtFlag) == nil
}
