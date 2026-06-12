//go:build !windows

package clear

import (
	"fmt"
	"os"
)

// Screen clears the terminal: cursor home + erase display + erase scrollback.
func Screen() {
	fmt.Fprint(os.Stdout, "\033[H\033[2J\033[3J")
}
