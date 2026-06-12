package s3adapter

import (
	"context"
	"io"
	"os"

	"github.com/aws/aws-sdk-go-v2/aws"
	awsconfig "github.com/aws/aws-sdk-go-v2/config"
	"github.com/aws/aws-sdk-go-v2/credentials"
	"github.com/aws/aws-sdk-go-v2/feature/s3/manager"
	"github.com/aws/aws-sdk-go-v2/service/s3"
	"github.com/aws/aws-sdk-go-v2/service/s3/types"
)

const (
	defaultEndpoint = "http://localhost:4566"
	defaultRegion   = "us-east-1"
	defaultBucket   = "xml-bucket"
	defaultKey      = "test"
	defaultSecret   = "test"
)

// Store implements ports.ObjectStore against S3-compatible storage.
type Store struct {
	client   *s3.Client
	uploader *manager.Uploader //nolint:staticcheck
	bucket   string
}

// NewStore creates a Store using LOCALSTACK defaults, overridable via env:
//   - AWS_S3_ENDPOINT  (default http://localhost:4566)
//   - AWS_S3_BUCKET    (default xml-bucket)
//   - AWS_REGION       (default us-east-1)
func NewStore(ctx context.Context) (*Store, error) {
	endpoint := envOrDefault("AWS_S3_ENDPOINT", defaultEndpoint)
	region := envOrDefault("AWS_REGION", defaultRegion)
	bucket := envOrDefault("AWS_S3_BUCKET", defaultBucket)

	cfg, err := awsconfig.LoadDefaultConfig(ctx,
		awsconfig.WithRegion(region),
		awsconfig.WithCredentialsProvider(
			credentials.NewStaticCredentialsProvider(defaultKey, defaultSecret, ""),
		),
	)
	if err != nil {
		return nil, err
	}

	client := s3.NewFromConfig(cfg, func(o *s3.Options) {
		o.UsePathStyle = true // required for LocalStack
		o.BaseEndpoint = aws.String(endpoint)
	})

	up := manager.NewUploader(client, func(u *manager.Uploader) { //nolint:staticcheck
		u.PartSize = 8 * 1024 * 1024 // 8 MB
		u.Concurrency = 4
	})

	return &Store{client: client, uploader: up, bucket: bucket}, nil
}

// PutStream uploads body to key in the configured bucket.
// size hint is used for Content-Length; pass -1 if unknown.
func (s *Store) PutStream(ctx context.Context, key string, body io.Reader, size int64) error {
	input := &s3.PutObjectInput{
		Bucket: aws.String(s.bucket),
		Key:    aws.String(key),
		Body:   body,
	}
	if size >= 0 {
		input.ContentLength = aws.Int64(size)
	}
	_, err := s.uploader.Upload(ctx, input) //nolint:staticcheck
	if err != nil {
		return TranslateAWSError(err)
	}
	return nil
}

// ListByPrefix lists all keys under prefix (paginates automatically).
func (s *Store) ListByPrefix(ctx context.Context, prefix string) ([]string, error) {
	var keys []string
	paginator := s3.NewListObjectsV2Paginator(s.client, &s3.ListObjectsV2Input{
		Bucket: aws.String(s.bucket),
		Prefix: aws.String(prefix),
	})
	for paginator.HasMorePages() {
		page, err := paginator.NextPage(ctx)
		if err != nil {
			return nil, TranslateAWSError(err)
		}
		for _, obj := range page.Contents {
			if obj.Key != nil {
				keys = append(keys, *obj.Key)
			}
		}
	}
	return keys, nil
}

// GetObject returns a ReadCloser for key. Caller must close it.
func (s *Store) GetObject(ctx context.Context, key string) (io.ReadCloser, error) {
	out, err := s.client.GetObject(ctx, &s3.GetObjectInput{
		Bucket: aws.String(s.bucket),
		Key:    aws.String(key),
	})
	if err != nil {
		return nil, TranslateAWSError(err)
	}
	return out.Body, nil
}

// DeleteByPrefix removes all objects whose key starts with prefix.
func (s *Store) DeleteByPrefix(ctx context.Context, prefix string) error {
	keys, err := s.ListByPrefix(ctx, prefix)
	if err != nil {
		return err
	}
	if len(keys) == 0 {
		return nil
	}

	const batchSize = 1000
	for i := 0; i < len(keys); i += batchSize {
		end := i + batchSize
		if end > len(keys) {
			end = len(keys)
		}
		batch := keys[i:end]

		objects := make([]types.ObjectIdentifier, len(batch))
		for j, k := range batch {
			k := k
			objects[j] = types.ObjectIdentifier{Key: aws.String(k)}
		}

		_, err := s.client.DeleteObjects(ctx, &s3.DeleteObjectsInput{
			Bucket: aws.String(s.bucket),
			Delete: &types.Delete{Objects: objects},
		})
		if err != nil {
			return TranslateAWSError(err)
		}
	}
	return nil
}

func envOrDefault(key, def string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return def
}
