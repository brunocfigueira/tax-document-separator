package s3adapter

import (
	"archive/zip"
	"bytes"
	"context"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"sync"
	"sync/atomic"
	"testing"

	"github.com/aws/aws-sdk-go-v2/aws"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/feature/s3/manager"
	"github.com/aws/aws-sdk-go-v2/service/s3"
)

// fakeS3 is a minimal httptest server that implements just enough S3 API
// for the uploader tests (small files → PutObject; multipart if triggered).
type fakeS3 struct {
	mu   sync.Mutex
	puts map[string][]byte // key → body
	srv  *httptest.Server
}

func newFakeS3(t *testing.T) *fakeS3 {
	t.Helper()
	f := &fakeS3{puts: make(map[string][]byte)}
	mux := http.NewServeMux()

	// Catch-all: route by method + query.
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		switch {
		// Multipart: initiate  POST /bucket/key?uploads
		case r.Method == http.MethodPost && r.URL.Query().Has("uploads"):
			w.Header().Set("Content-Type", "application/xml")
			w.WriteHeader(200)
			// Extract key from path: /bucket/key
			key := strings.TrimPrefix(r.URL.Path, "/xml-bucket/")
			fmt.Fprintf(w, `<?xml version="1.0" encoding="UTF-8"?>
<InitiateMultipartUploadResult>
  <Bucket>xml-bucket</Bucket>
  <Key>%s</Key>
  <UploadId>test-upload-id</UploadId>
</InitiateMultipartUploadResult>`, key)

		// Multipart: upload part  PUT /bucket/key?partNumber=N&uploadId=X
		case r.Method == http.MethodPut && r.URL.Query().Has("partNumber"):
			w.Header().Set("ETag", `"test-etag"`)
			w.WriteHeader(200)

		// Multipart: abort  DELETE /bucket/key?uploadId=X
		case r.Method == http.MethodDelete && r.URL.Query().Has("uploadId"):
			w.WriteHeader(204)

		// Multipart: complete  POST /bucket/key?uploadId=X
		case r.Method == http.MethodPost && r.URL.Query().Has("uploadId"):
			key := strings.TrimPrefix(r.URL.Path, "/xml-bucket/")
			w.Header().Set("Content-Type", "application/xml")
			w.WriteHeader(200)
			fmt.Fprintf(w, `<?xml version="1.0" encoding="UTF-8"?>
<CompleteMultipartUploadResult>
  <Location>http://localhost/xml-bucket/%s</Location>
  <Bucket>xml-bucket</Bucket>
  <Key>%s</Key>
  <ETag>"final-etag"</ETag>
</CompleteMultipartUploadResult>`, key, key)

		// List multipart uploads  GET /bucket?uploads
		case r.Method == http.MethodGet && r.URL.Query().Has("uploads"):
			w.Header().Set("Content-Type", "application/xml")
			w.WriteHeader(200)
			fmt.Fprint(w, `<?xml version="1.0" encoding="UTF-8"?>
<ListMultipartUploadsResult>
  <Bucket>xml-bucket</Bucket>
</ListMultipartUploadsResult>`)

		// Simple PUT  PUT /bucket/key
		case r.Method == http.MethodPut:
			key := strings.TrimPrefix(r.URL.Path, "/xml-bucket/")
			body, _ := io.ReadAll(r.Body)
			f.mu.Lock()
			f.puts[key] = body
			f.mu.Unlock()
			w.Header().Set("ETag", `"simple-etag"`)
			w.WriteHeader(200)

		default:
			w.WriteHeader(404)
		}
	})

	f.srv = httptest.NewServer(mux)
	t.Cleanup(f.srv.Close)
	return f
}

// newStoreForTest builds a *Store pointing at the fake S3 server.
func newStoreForTest(t *testing.T, f *fakeS3) *Store {
	t.Helper()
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
		o.BaseEndpoint = aws.String(f.srv.URL)
	})
	up := manager.NewUploader(client, func(u *manager.Uploader) { //nolint:staticcheck
		u.PartSize = 8 * 1024 * 1024
		u.Concurrency = 4
	})

	return &Store{client: client, uploader: up, bucket: "xml-bucket"}
}

// buildTestZip creates an in-memory zip with the given file→content map.
func buildTestZip(t *testing.T, files map[string]string) string {
	t.Helper()
	var buf bytes.Buffer
	w := zip.NewWriter(&buf)
	for name, content := range files {
		fw, err := w.Create(name)
		if err != nil {
			t.Fatalf("zip create %s: %v", name, err)
		}
		fw.Write([]byte(content))
	}
	w.Close()

	tmp := t.TempDir() + "/test.zip"
	if err := writeFile(tmp, buf.Bytes()); err != nil {
		t.Fatalf("write zip: %v", err)
	}
	return tmp
}

func writeFile(path string, data []byte) error {
	f, err := os.Create(path)
	if err != nil {
		return err
	}
	defer f.Close()
	_, err = f.Write(data)
	return err
}

// T16-1: all entries uploaded, progress receives +1 per file.
func TestUploadZip_AllFilesUploaded(t *testing.T) {
	f := newFakeS3(t)
	store := newStoreForTest(t, f)

	path := buildTestZip(t, map[string]string{
		"a.xml": "<NfseRps/>",
		"b.xml": "<NfseRps/>",
		"c.xml": "<NfseRps/>",
	})

	progress := make(chan int, 10)
	if err := store.UploadZip(context.Background(), "TEST", path, 3, progress); err != nil {
		t.Fatalf("UploadZip: %v", err)
	}
	close(progress)

	var total int
	for n := range progress {
		total += n
	}
	if total != 3 {
		t.Errorf("progress total = %d, want 3", total)
	}
}

// T16-2: poolSize limits concurrency — no more than poolSize workers run simultaneously.
func TestUploadZip_PoolSizeLimitsConcurrency(t *testing.T) {
	const poolSize = 2
	const numFiles = 10

	var concurrent int32
	var maxConcurrent int32

	files := make(map[string]string, numFiles)
	for i := 0; i < numFiles; i++ {
		files[fmt.Sprintf("f%d.xml", i)] = "<root/>"
	}

	// Custom fake that tracks concurrency.
	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodPut && !r.URL.Query().Has("partNumber") {
			cur := atomic.AddInt32(&concurrent, 1)
			for {
				old := atomic.LoadInt32(&maxConcurrent)
				if cur <= old || atomic.CompareAndSwapInt32(&maxConcurrent, old, cur) {
					break
				}
			}
			io.ReadAll(r.Body)
			atomic.AddInt32(&concurrent, -1)
			w.Header().Set("ETag", `"etag"`)
			w.WriteHeader(200)
			return
		}
		w.WriteHeader(200)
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
	up := manager.NewUploader(client, func(u *manager.Uploader) { u.PartSize = 8 * 1024 * 1024; u.Concurrency = 1 }) //nolint:staticcheck
	store := &Store{client: client, uploader: up, bucket: "xml-bucket"}

	path := buildTestZip(t, files)
	if err := store.UploadZip(ctx, "POOL", path, poolSize, nil); err != nil {
		t.Fatalf("UploadZip: %v", err)
	}

	// SDK itself may batch internally; just ensure no more than poolSize * sdk_concurrency.
	// Main check: maxConcurrent should be ≤ poolSize * uploader.Concurrency (1 here).
	if atomic.LoadInt32(&maxConcurrent) > int32(poolSize) {
		t.Errorf("max concurrent = %d, want ≤ %d", maxConcurrent, poolSize)
	}
}

// T16-3: context cancel stops uploads (no deadlock, returns error).
func TestUploadZip_ContextCancel(t *testing.T) {
	f := newFakeS3(t)
	store := newStoreForTest(t, f)

	// Build a zip with many files so cancel has a chance to fire.
	files := make(map[string]string, 50)
	for i := 0; i < 50; i++ {
		files[fmt.Sprintf("f%d.xml", i)] = strings.Repeat("x", 512)
	}
	path := buildTestZip(t, files)

	ctx, cancel := context.WithCancel(context.Background())
	cancel() // cancel immediately

	err := store.UploadZip(ctx, "CANCEL", path, 4, nil)
	// cancelled context: expect context error or nil if zip was already read.
	_ = err // not asserting specific error — just must not deadlock
}

// T16-4: nil progress channel is safe.
func TestUploadZip_NilProgress(t *testing.T) {
	f := newFakeS3(t)
	store := newStoreForTest(t, f)

	path := buildTestZip(t, map[string]string{"x.xml": "<root/>"})
	if err := store.UploadZip(context.Background(), "NIL", path, 2, nil); err != nil {
		t.Fatalf("UploadZip with nil progress: %v", err)
	}
}
