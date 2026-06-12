package s3adapter

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"github.com/aws/aws-sdk-go-v2/aws"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/feature/s3/manager"
	"github.com/aws/aws-sdk-go-v2/service/s3"
)

// fakeS3Download serves a fixed set of objects for download tests.
// objects: key → content
func newFakeS3Download(t *testing.T, objects map[string]string) *Store {
	t.Helper()

	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		switch r.Method {
		case http.MethodGet:
			if r.URL.Query().Has("list-type") || r.URL.Query().Has("prefix") || r.URL.RawQuery == "" && strings.Count(r.URL.Path, "/") == 1 {
				// ListObjectsV2
				bucket := strings.TrimPrefix(r.URL.Path, "/")
				bucket = strings.Split(bucket, "/")[0]
				prefix := r.URL.Query().Get("prefix")

				var items strings.Builder
				for key := range objects {
					if strings.HasPrefix(key, prefix) {
						fmt.Fprintf(&items, "<Contents><Key>%s</Key><Size>%d</Size></Contents>", key, len(objects[key]))
					}
				}
				w.Header().Set("Content-Type", "application/xml")
				fmt.Fprintf(w, `<?xml version="1.0"?>
<ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/">
  <Name>%s</Name>
  <IsTruncated>false</IsTruncated>
  %s
</ListBucketResult>`, bucket, items.String())
				return
			}

			// GetObject: path is /bucket/key
			parts := strings.SplitN(strings.TrimPrefix(r.URL.Path, "/"), "/", 2)
			if len(parts) != 2 {
				w.WriteHeader(404)
				return
			}
			key := parts[1]
			content, ok := objects[key]
			if !ok {
				w.WriteHeader(404)
				return
			}
			w.Header().Set("Content-Type", "application/octet-stream")
			fmt.Fprint(w, content)

		default:
			w.WriteHeader(405)
		}
	})

	srv := httptest.NewServer(mux)
	t.Cleanup(srv.Close)

	ctx := context.Background()
	cfg, err := awsconfig.LoadDefaultConfig(ctx,
		awsconfig.WithRegion("us-east-1"),
		awsconfig.WithCredentialsProvider(credentials.NewStaticCredentialsProvider("test", "test", "")),
	)
	if err != nil {
		t.Fatalf("load config: %v", err)
	}
	client := s3.NewFromConfig(cfg, func(o *s3.Options) {
		o.UsePathStyle = true
		o.BaseEndpoint = aws.String(srv.URL)
	})
	up := manager.NewUploader(client, func(u *manager.Uploader) {}) //nolint:staticcheck
	return &Store{client: client, uploader: up, bucket: "xml-bucket"}
}

// T17-1: all objects downloaded, progress = number of files.
func TestDownloadPrefix_AllFiles(t *testing.T) {
	objects := map[string]string{
		"ABC/files/xml/nfe/a.xml":  "<NfeProc/>",
		"ABC/files/xml/nfe/b.xml":  "<NfeProc/>",
		"ABC/files/xml/nfse/c.xml": "<NfseRps/>",
	}
	store := newFakeS3Download(t, objects)
	destDir := t.TempDir()

	progress := make(chan int, 10)
	if err := store.DownloadPrefix(context.Background(), "ABC/", destDir, 4, progress); err != nil {
		t.Fatalf("DownloadPrefix: %v", err)
	}
	close(progress)

	var total int
	for n := range progress {
		total += n
	}
	if total != 3 {
		t.Errorf("progress total = %d, want 3", total)
	}

	// Verify files exist with correct content.
	for key, wantContent := range objects {
		path := filepath.Join(destDir, filepath.FromSlash(key))
		data, err := os.ReadFile(path)
		if err != nil {
			t.Errorf("missing file %s: %v", path, err)
			continue
		}
		if string(data) != wantContent {
			t.Errorf("file %s: got %q, want %q", key, data, wantContent)
		}
	}
}

// T17-2: subpath preserved under destDir.
func TestDownloadPrefix_SubpathPreserved(t *testing.T) {
	objects := map[string]string{
		"PREFIX/files/xml/nfe/deep/nested.xml": "content",
	}
	store := newFakeS3Download(t, objects)
	destDir := t.TempDir()

	if err := store.DownloadPrefix(context.Background(), "PREFIX/", destDir, 2, nil); err != nil {
		t.Fatalf("DownloadPrefix: %v", err)
	}

	expected := filepath.Join(destDir, "PREFIX", "files", "xml", "nfe", "deep", "nested.xml")
	if _, err := os.Stat(expected); err != nil {
		t.Errorf("expected file at %s: %v", expected, err)
	}
}

// T17-3: nil progress is safe.
func TestDownloadPrefix_NilProgress(t *testing.T) {
	objects := map[string]string{"P/x.xml": "data"}
	store := newFakeS3Download(t, objects)
	destDir := t.TempDir()
	if err := store.DownloadPrefix(context.Background(), "P/", destDir, 2, nil); err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
}

// T17-4: empty prefix returns no error (nothing to download).
func TestDownloadPrefix_Empty(t *testing.T) {
	store := newFakeS3Download(t, map[string]string{})
	destDir := t.TempDir()
	if err := store.DownloadPrefix(context.Background(), "MISSING/", destDir, 2, nil); err != nil {
		t.Fatalf("unexpected error for empty prefix: %v", err)
	}
}

// T17-5: context cancel stops downloads (no deadlock).
func TestDownloadPrefix_ContextCancel(t *testing.T) {
	objects := make(map[string]string, 50)
	for i := 0; i < 50; i++ {
		objects[fmt.Sprintf("CANCEL/files/f%d.xml", i)] = strings.Repeat("x", 1024)
	}

	// Slow server — sleep-like via response body.
	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet && (r.URL.Query().Has("list-type") || r.URL.Query().Has("prefix")) {
			var items strings.Builder
			for key := range objects {
				fmt.Fprintf(&items, "<Contents><Key>%s</Key><Size>1024</Size></Contents>", key)
			}
			w.Header().Set("Content-Type", "application/xml")
			fmt.Fprintf(w, `<?xml version="1.0"?><ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/"><IsTruncated>false</IsTruncated>%s</ListBucketResult>`, items.String())
			return
		}
		// Slow object: drain context then 200
		<-r.Context().Done()
		w.WriteHeader(500)
		io.WriteString(w, "cancelled")
	})
	srv := httptest.NewServer(mux)
	defer srv.Close()

	ctx := context.Background()
	cfg, _ := awsconfig.LoadDefaultConfig(ctx,
		awsconfig.WithRegion("us-east-1"),
		awsconfig.WithCredentialsProvider(credentials.NewStaticCredentialsProvider("test", "test", "")),
	)
	client := s3.NewFromConfig(cfg, func(o *s3.Options) {
		o.UsePathStyle = true
		o.BaseEndpoint = aws.String(srv.URL)
	})
	up := manager.NewUploader(client, func(u *manager.Uploader) {}) //nolint:staticcheck
	store := &Store{client: client, uploader: up, bucket: "xml-bucket"}

	cancelCtx, cancel := context.WithCancel(context.Background())
	cancel() // cancel immediately

	destDir := t.TempDir()
	err := store.DownloadPrefix(cancelCtx, "CANCEL/", destDir, 4, nil)
	_ = err // expect error or nil; must not deadlock
}
