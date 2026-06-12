package s3adapter

import (
	"context"
	"errors"
	"fmt"
	"net"
	"strings"
	"testing"

	"github.com/aws/smithy-go"
)

type fakeAPIError struct {
	code    string
	message string
}

func (e *fakeAPIError) Error() string                 { return e.code + ": " + e.message }
func (e *fakeAPIError) ErrorCode() string             { return e.code }
func (e *fakeAPIError) ErrorMessage() string          { return e.message }
func (e *fakeAPIError) ErrorFault() smithy.ErrorFault { return smithy.FaultUnknown }

func TestTranslateAWSError_nil(t *testing.T) {
	if TranslateAWSError(nil) != nil {
		t.Error("nil should stay nil")
	}
}

func TestTranslateAWSError_contextCanceled(t *testing.T) {
	err := TranslateAWSError(context.Canceled)
	if err == nil || !strings.Contains(err.Error(), "cancelada") {
		t.Errorf("expected PT-BR cancellation message, got: %v", err)
	}
	if !errors.Is(err, context.Canceled) {
		t.Error("original error should be wrapped")
	}
}

func TestTranslateAWSError_networkRefused(t *testing.T) {
	netErr := &net.OpError{Op: "dial", Err: fmt.Errorf("connection refused")}
	err := TranslateAWSError(netErr)
	if !strings.Contains(err.Error(), "indisponível") {
		t.Errorf("expected PT-BR network error, got: %v", err)
	}
}

func TestTranslateAWSError_smithyCodes(t *testing.T) {
	cases := []struct {
		code     string
		wantPTBR string
	}{
		{"AccessDenied", "acesso negado"},
		{"InvalidAccessKeyId", "credenciais AWS inválidas"},
		{"SignatureDoesNotMatch", "assinatura incorreta"},
		{"RequestTimeout", "timeout"},
		{"BucketAlreadyExists", "já existe"},
		{"EntityTooLarge", "tamanho máximo"},
		{"ServiceUnavailable", "temporariamente indisponível"},
		{"Throttling", "Pool Threads"},
	}
	for _, tc := range cases {
		t.Run(tc.code, func(t *testing.T) {
			orig := &fakeAPIError{code: tc.code, message: "detail"}
			err := TranslateAWSError(orig)
			if err == nil {
				t.Fatal("expected error")
			}
			if !strings.Contains(strings.ToLower(err.Error()), strings.ToLower(tc.wantPTBR)) {
				t.Errorf("TranslateAWSError(%s) = %q, want substring %q", tc.code, err.Error(), tc.wantPTBR)
			}
		})
	}
}

func TestTranslateAWSError_genericSmithyFallback(t *testing.T) {
	orig := &fakeAPIError{code: "SomeUnknownCode", message: "detail"}
	err := TranslateAWSError(orig)
	if !strings.Contains(err.Error(), "SomeUnknownCode") {
		t.Errorf("expected original code preserved in message, got: %v", err)
	}
}

func TestTranslateAWSError_unknownPreserved(t *testing.T) {
	orig := errors.New("random error")
	if TranslateAWSError(orig) != orig {
		t.Error("unknown errors should be returned unchanged")
	}
}
