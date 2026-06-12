package zipreader_test

import (
	"archive/zip"
	"bytes"
	"os"
	"path/filepath"
	"testing"
)

// buildNestedZip builds a zip N levels deep.
// Level 1 = innermost: contains "nfse-001.xml".
// Level N = outermost: named outerN.zip, each wraps the level below.
func buildNestedZip(t *testing.T, levels int) string {
	t.Helper()

	// Build from inside out.
	// content at deepest level is an XML file.
	var currentZipBytes []byte

	// innermost: just the xml file
	{
		var buf bytes.Buffer
		w := zip.NewWriter(&buf)
		fw, err := w.Create("nfse-001.xml")
		if err != nil {
			t.Fatalf("create xml entry: %v", err)
		}
		fw.Write([]byte(`<NfseRps><InfRps><Id>nfse-001</Id></InfRps></NfseRps>`))
		w.Close()
		currentZipBytes = buf.Bytes()
	}

	// wrap levels-1 times (the innermost already is level 1)
	for i := 2; i <= levels; i++ {
		var buf bytes.Buffer
		w := zip.NewWriter(&buf)
		name := "inner.zip"
		fw, err := w.Create(name)
		if err != nil {
			t.Fatalf("create inner.zip entry at level %d: %v", i, err)
		}
		fw.Write(currentZipBytes)
		w.Close()
		currentZipBytes = buf.Bytes()
	}

	// write to testdata/
	dir := "testdata"
	os.MkdirAll(dir, 0755)
	path := filepath.Join(dir, fixtureNameForLevels(levels))
	if err := os.WriteFile(path, currentZipBytes, 0644); err != nil {
		t.Fatalf("write fixture: %v", err)
	}
	return path
}

func fixtureNameForLevels(levels int) string {
	switch levels {
	case 3:
		return "nested-3.zip"
	case 6:
		return "nested-6.zip"
	default:
		return "nested-custom.zip"
	}
}
