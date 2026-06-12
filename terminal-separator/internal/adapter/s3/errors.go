package s3adapter

import (
	"context"
	"errors"
	"fmt"
	"net"
	"strings"

	"github.com/aws/aws-sdk-go-v2/service/s3/types"
	"github.com/aws/smithy-go"
)

// TranslateAWSError wraps an AWS SDK error with a PT-BR message while
// preserving the original via errors.Unwrap / errors.Is / errors.As.
func TranslateAWSError(err error) error {
	if err == nil {
		return nil
	}

	// context cancelled
	if errors.Is(err, context.Canceled) {
		return fmt.Errorf("operação cancelada pelo usuário: %w", err)
	}

	// network-level: connection refused / timeout
	var netErr *net.OpError
	if errors.As(err, &netErr) {
		return fmt.Errorf("S3 indisponível no endpoint configurado: %w", err)
	}

	// typed S3 errors
	var noSuchBucket *types.NoSuchBucket
	if errors.As(err, &noSuchBucket) {
		return fmt.Errorf("bucket não encontrado: %w", err)
	}

	var noSuchKey *types.NoSuchKey
	if errors.As(err, &noSuchKey) {
		return fmt.Errorf("arquivo não encontrado no S3: %w", err)
	}

	// smithy API errors (code-based)
	var apiErr smithy.APIError
	if errors.As(err, &apiErr) {
		switch apiErr.ErrorCode() {
		case "AccessDenied":
			return fmt.Errorf("acesso negado às credenciais AWS: %w", err)
		case "InvalidAccessKeyId":
			return fmt.Errorf("credenciais AWS inválidas: %w", err)
		case "SignatureDoesNotMatch":
			return fmt.Errorf("credenciais AWS inválidas (assinatura incorreta): %w", err)
		case "RequestTimeout", "RequestTimeTooSkewed":
			return fmt.Errorf("timeout de rede com o S3: %w", err)
		case "BucketAlreadyExists", "BucketAlreadyOwnedByYou":
			return fmt.Errorf("bucket já existe: %w", err)
		case "EntityTooLarge":
			return fmt.Errorf("arquivo excede o tamanho máximo permitido pelo S3: %w", err)
		case "ServiceUnavailable", "SlowDown":
			return fmt.Errorf("serviço S3 temporariamente indisponível (limite de taxa): %w", err)
		case "Throttling":
			return fmt.Errorf("muitas requisições ao S3 — reduza o Pool Threads e tente novamente: %w", err)
		case "NoSuchUpload":
			return fmt.Errorf("upload multipart não encontrado (pode ter expirado): %w", err)
		}
		// generic smithy error
		return fmt.Errorf("erro AWS (%s): %s: %w", apiErr.ErrorCode(), apiErr.ErrorMessage(), err)
	}

	// string-based fallback (for connection errors not typed above)
	msg := err.Error()
	if strings.Contains(msg, "connection refused") || strings.Contains(msg, "no such host") {
		return fmt.Errorf("S3 indisponível no endpoint configurado: %w", err)
	}

	return err
}
