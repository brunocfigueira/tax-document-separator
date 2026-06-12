package s3adapter

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/aws/aws-sdk-go-v2/aws"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/feature/s3/manager"
	"github.com/aws/aws-sdk-go-v2/service/s3"
)

// mockStore is an in-memory implementation of ports.ObjectStore for unit tests.
// It does NOT require a running LocalStack.
type mockStore struct {
	objects map[string]string
}

func newMockStore() *mockStore {
	return &mockStore{objects: make(map[string]string)}
}

func (m *mockStore) PutStream(_ context.Context, key string, body io.Reader, _ int64) error {
	data, err := io.ReadAll(body)
	if err != nil {
		return err
	}
	m.objects[key] = string(data)
	return nil
}

func (m *mockStore) ListByPrefix(_ context.Context, prefix string) ([]string, error) {
	var keys []string
	for k := range m.objects {
		if strings.HasPrefix(k, prefix) {
			keys = append(keys, k)
		}
	}
	return keys, nil
}

func (m *mockStore) GetObject(_ context.Context, key string) (io.ReadCloser, error) {
	v, ok := m.objects[key]
	if !ok {
		return nil, &notFoundError{key: key}
	}
	return io.NopCloser(strings.NewReader(v)), nil
}

type notFoundError struct{ key string }

func (e *notFoundError) Error() string { return "not found: " + e.key }

// --- tests using mock ---

func TestMockStore_PutAndGet(t *testing.T) {
	ctx := context.Background()
	s := newMockStore()

	err := s.PutStream(ctx, "prefix/files/doc.xml", strings.NewReader("content"), 7)
	if err != nil {
		t.Fatalf("PutStream: %v", err)
	}

	rc, err := s.GetObject(ctx, "prefix/files/doc.xml")
	if err != nil {
		t.Fatalf("GetObject: %v", err)
	}
	defer rc.Close()

	data, _ := io.ReadAll(rc)
	if string(data) != "content" {
		t.Errorf("got %q, want %q", data, "content")
	}
}

func TestMockStore_ListByPrefix(t *testing.T) {
	ctx := context.Background()
	s := newMockStore()

	s.PutStream(ctx, "ABC/files/a.xml", strings.NewReader("a"), 1)
	s.PutStream(ctx, "ABC/files/b.xml", strings.NewReader("b"), 1)
	s.PutStream(ctx, "XYZ/files/c.xml", strings.NewReader("c"), 1)

	keys, err := s.ListByPrefix(ctx, "ABC/")
	if err != nil {
		t.Fatalf("ListByPrefix: %v", err)
	}
	if len(keys) != 2 {
		t.Errorf("ListByPrefix returned %d keys, want 2", len(keys))
	}
}

func TestMockStore_GetNotFound(t *testing.T) {
	ctx := context.Background()
	s := newMockStore()

	_, err := s.GetObject(ctx, "missing/key")
	if err == nil {
		t.Error("expected error for missing key")
	}
}

// TestTranslateAWSError_integration is kept in errors_test.go.
// This file only tests mock behaviour + verifies the store interface shape.
var _ = (*Store)(nil) // compile-time: Store must exist

// --- helpers for real Store tests using httptest ---

// newFakeS3Store builds a *Store backed by an httptest server.
// objects: key → content (for GET); PUT/DELETE accepted unconditionally.
func newFakeS3Store(t *testing.T, objects map[string]string) *Store {
	t.Helper()
	bucket := "xml-bucket"

	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		switch r.Method {
		case http.MethodGet:
			if r.URL.Query().Has("list-type") {
				prefix := r.URL.Query().Get("prefix")
				var items strings.Builder
				for key, content := range objects {
					if strings.HasPrefix(key, prefix) {
						fmt.Fprintf(&items, "<Contents><Key>%s</Key><Size>%d</Size></Contents>", key, len(content))
					}
				}
				w.Header().Set("Content-Type", "application/xml")
				fmt.Fprintf(w, `<?xml version="1.0"?><ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/"><Name>%s</Name><IsTruncated>false</IsTruncated>%s</ListBucketResult>`, bucket, items.String())
				return
			}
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
		case http.MethodPut:
			w.WriteHeader(200)
		case http.MethodDelete:
			w.WriteHeader(204)
		case http.MethodPost:
			// DeleteObjects batch
			w.Header().Set("Content-Type", "application/xml")
			fmt.Fprint(w, `<?xml version="1.0"?><DeleteResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/"></DeleteResult>`)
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
		t.Fatalf("load aws config: %v", err)
	}
	client := s3.NewFromConfig(cfg, func(o *s3.Options) {
		o.UsePathStyle = true
		o.BaseEndpoint = aws.String(srv.URL)
	})
	up := manager.NewUploader(client, func(u *manager.Uploader) {}) //nolint:staticcheck
	return &Store{client: client, uploader: up, bucket: bucket}
}

func TestStore_PutStream(t *testing.T) {
	store := newFakeS3Store(t, map[string]string{})
	err := store.PutStream(context.Background(), "prefix/files/a.xml", strings.NewReader("hello"), 5)
	if err != nil {
		t.Fatalf("PutStream: %v", err)
	}
}

func TestStore_ListByPrefix_Real(t *testing.T) {
	objects := map[string]string{
		"ABC/files/a.xml": "aaa",
		"ABC/files/b.xml": "bbb",
		"XYZ/files/c.xml": "ccc",
	}
	store := newFakeS3Store(t, objects)
	keys, err := store.ListByPrefix(context.Background(), "ABC/")
	if err != nil {
		t.Fatalf("ListByPrefix: %v", err)
	}
	if len(keys) != 2 {
		t.Errorf("got %d keys, want 2", len(keys))
	}
}

func TestStore_GetObject_Real(t *testing.T) {
	objects := map[string]string{"prefix/files/doc.xml": "content"}
	store := newFakeS3Store(t, objects)
	rc, err := store.GetObject(context.Background(), "prefix/files/doc.xml")
	if err != nil {
		t.Fatalf("GetObject: %v", err)
	}
	defer rc.Close()
	data, _ := io.ReadAll(rc)
	if string(data) != "content" {
		t.Errorf("got %q, want %q", data, "content")
	}
}

func TestStore_DeleteByPrefix_Real(t *testing.T) {
	objects := map[string]string{
		"DEL/files/a.xml": "a",
		"DEL/files/b.xml": "b",
	}
	store := newFakeS3Store(t, objects)
	err := store.DeleteByPrefix(context.Background(), "DEL/")
	if err != nil {
		t.Fatalf("DeleteByPrefix: %v", err)
	}
}

func TestStore_DeleteByPrefix_Empty(t *testing.T) {
	store := newFakeS3Store(t, map[string]string{})
	err := store.DeleteByPrefix(context.Background(), "NONE/")
	if err != nil {
		t.Fatalf("DeleteByPrefix empty: %v", err)
	}
}

func TestEnvOrDefault(t *testing.T) {
	t.Setenv("TEST_ENV_KEY", "override")
	if got := envOrDefault("TEST_ENV_KEY", "default"); got != "override" {
		t.Errorf("got %q, want override", got)
	}
	t.Setenv("TEST_ENV_KEY", "")
	if got := envOrDefault("TEST_ENV_KEY", "default"); got != "default" {
		t.Errorf("got %q, want default", got)
	}
}

func TestNewStore_EnvOverride(t *testing.T) {
	// Spin up a fake S3 server so NewStore can load credentials and connect.
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(200)
	}))
	defer srv.Close()

	t.Setenv("AWS_S3_ENDPOINT", srv.URL)
	t.Setenv("AWS_REGION", "us-east-1")
	t.Setenv("AWS_S3_BUCKET", "test-bucket")

	store, err := NewStore(context.Background())
	if err != nil {
		t.Fatalf("NewStore: %v", err)
	}
	if store.bucket != "test-bucket" {
		t.Errorf("bucket = %q, want test-bucket", store.bucket)
	}
}

func TestNewStore_DefaultEnv(t *testing.T) {
	t.Setenv("AWS_S3_ENDPOINT", "")
	t.Setenv("AWS_REGION", "")
	t.Setenv("AWS_S3_BUCKET", "")

	store, err := NewStore(context.Background())
	if err != nil {
		t.Fatalf("NewStore: %v", err)
	}
	if store.bucket != defaultBucket {
		t.Errorf("bucket = %q, want %q", store.bucket, defaultBucket)
	}
}
