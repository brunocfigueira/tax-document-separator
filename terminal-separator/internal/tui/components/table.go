package components

import (
	"fmt"
	"io"
	"os"
	"text/tabwriter"
)

// TableData holds everything needed to render one table.
type TableData struct {
	Title   string
	Headers []string
	Rows    [][]string
}

// PrintTable renders a single titled table to stdout using tabwriter.
func PrintTable(title string, headers []string, rows [][]string) {
	printTableTo(os.Stdout, title, headers, rows)
}

// PrintTwoTables renders two tables stacked vertically to stdout.
func PrintTwoTables(t1, t2 TableData) {
	printTableTo(os.Stdout, t1.Title, t1.Headers, t1.Rows)
	fmt.Fprintln(os.Stdout)
	printTableTo(os.Stdout, t2.Title, t2.Headers, t2.Rows)
}

// RenderTable writes a table to w. Use for testing or embedding in other screens.
func RenderTable(w io.Writer, title string, headers []string, rows [][]string) {
	printTableTo(w, title, headers, rows)
}

// RenderTwoTables writes two stacked tables to w.
func RenderTwoTables(w io.Writer, t1, t2 TableData) {
	printTableTo(w, t1.Title, t1.Headers, t1.Rows)
	fmt.Fprintln(w)
	printTableTo(w, t2.Title, t2.Headers, t2.Rows)
}

// printTableTo writes a table to w — used internally and in tests.
func printTableTo(w io.Writer, title string, headers []string, rows [][]string) {
	fmt.Fprintln(w, title)
	fmt.Fprintln(w, separator(40))

	tw := tabwriter.NewWriter(w, 0, 0, 2, ' ', 0)

	// header row
	for i, h := range headers {
		if i > 0 {
			fmt.Fprint(tw, "\t")
		}
		fmt.Fprint(tw, h)
	}
	fmt.Fprintln(tw)

	// divider
	for i, h := range headers {
		if i > 0 {
			fmt.Fprint(tw, "\t")
		}
		fmt.Fprint(tw, separator(len(h)))
	}
	fmt.Fprintln(tw)

	// data rows — wrap long cells with newlines (no truncation)
	for _, row := range rows {
		for i, cell := range row {
			if i > 0 {
				fmt.Fprint(tw, "\t")
			}
			fmt.Fprint(tw, cell)
		}
		fmt.Fprintln(tw)
	}

	tw.Flush()
}

func separator(n int) string {
	s := ""
	for i := 0; i < n; i++ {
		s += "-"
	}
	return s
}
