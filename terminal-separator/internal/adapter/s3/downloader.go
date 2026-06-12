package s3adapter

import (
	"context"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strings"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/s3"
	"golang.org/x/sync/errgroup"
)

// DownloadPrefix downloads all objects whose key starts with prefix into destDir,
// preserving the full key as a relative subpath under destDir.
// progress receives +1 for each successfully downloaded file.
func (s *Store) DownloadPrefix(
	ctx context.Context,
	prefix string,
	destDir string,
	poolSize int,
	progress chan<- int,
) error {
	if poolSize <= 0 {
		poolSize = 10
	}

	keys, err := s.ListByPrefix(ctx, prefix)
	if err != nil {
		return fmt.Errorf("listar objetos: %w", err)
	}

	g, gctx := errgroup.WithContext(ctx)
	sem := make(chan struct{}, poolSize)

	for _, key := range keys {
		k := key
		sem <- struct{}{}
		g.Go(func() error {
			defer func() { <-sem }()
			return s.downloadOne(gctx, k, destDir, progress)
		})
	}

	return g.Wait()
}

func (s *Store) downloadOne(ctx context.Context, key, destDir string, progress chan<- int) error {
	// Preserve full key path under destDir.
	// key: "PREFIX/files/xml/nfe/x.xml" → destDir/PREFIX/files/xml/nfe/x.xml
	rel := filepath.FromSlash(strings.TrimPrefix(key, "/"))
	dest := filepath.Join(destDir, rel)

	if err := os.MkdirAll(filepath.Dir(dest), 0755); err != nil {
		return fmt.Errorf("criar diretório %q: %w", filepath.Dir(dest), err)
	}

	out, err := s.client.GetObject(ctx, &s3.GetObjectInput{
		Bucket: aws.String(s.bucket),
		Key:    aws.String(key),
	})
	if err != nil {
		return TranslateAWSError(err)
	}
	defer out.Body.Close()

	f, err := os.Create(dest)
	if err != nil {
		return fmt.Errorf("criar arquivo %q: %w", dest, err)
	}
	defer f.Close()

	if _, err := io.Copy(f, out.Body); err != nil {
		return fmt.Errorf("gravar %q: %w", dest, err)
	}

	if progress != nil {
		select {
		case progress <- 1:
		default:
		}
	}
	return nil
}
