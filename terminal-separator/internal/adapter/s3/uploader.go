package s3adapter

import (
	"context"
	"fmt"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/s3"
	"golang.org/x/sync/errgroup"

	"github.com/sankhya/terminal-separator/internal/adapter/zipreader"
)

// UploadZip streams all entries from zipPath to S3 under prefix/ using a worker pool.
// progress receives +1 for each successfully uploaded file.
// On context cancellation any in-flight multipart uploads are aborted.
func (s *Store) UploadZip(
	ctx context.Context,
	prefix string,
	zipPath string,
	poolSize int,
	progress chan<- int,
) error {
	if poolSize <= 0 {
		poolSize = 10
	}

	r := zipreader.New()
	entries, errc := r.StreamEntries(ctx, zipPath)

	// errgroup with cancel so a worker failure stops all others.
	g, gctx := errgroup.WithContext(ctx)

	sem := make(chan struct{}, poolSize)

	for entry := range entries {
		e := entry // capture

		sem <- struct{}{} // acquire slot
		g.Go(func() error {
			defer func() { <-sem }() // release slot

			rc, err := e.Open()
			if err != nil {
				return fmt.Errorf("abrir entry %q: %w", e.Name, err)
			}
			defer rc.Close()

			key := prefix + "/files/" + e.Name
			input := &s3.PutObjectInput{
				Bucket:        aws.String(s.bucket),
				Key:           aws.String(key),
				Body:          rc,
				ContentLength: aws.Int64(e.Size),
			}

			if _, err := s.uploader.Upload(gctx, input); err != nil { //nolint:staticcheck
				// Abort pending multipart on cancel.
				if gctx.Err() != nil {
					s.abortMultipart(context.Background(), key) //nolint:contextcheck
				}
				return TranslateAWSError(err)
			}

			if progress != nil {
				select {
				case progress <- 1:
				default:
				}
			}
			return nil
		})
	}

	// Check if the zipreader itself emitted an error.
	var readerErr error
	for e := range errc {
		if readerErr == nil {
			readerErr = e
		}
	}

	if err := g.Wait(); err != nil {
		return err
	}
	return readerErr
}

// abortMultipart silently aborts any incomplete multipart upload for key.
// Called best-effort on cancel — failures are ignored.
func (s *Store) abortMultipart(ctx context.Context, key string) {
	out, err := s.client.ListMultipartUploads(ctx, &s3.ListMultipartUploadsInput{
		Bucket: aws.String(s.bucket),
		Prefix: aws.String(key),
	})
	if err != nil {
		return
	}
	for _, u := range out.Uploads {
		if u.Key != nil && *u.Key == key && u.UploadId != nil {
			s.client.AbortMultipartUpload(ctx, &s3.AbortMultipartUploadInput{ //nolint:errcheck
				Bucket:   aws.String(s.bucket),
				Key:      u.Key,
				UploadId: u.UploadId,
			})
		}
	}
}
