VERSION   ?= dev
GIT_COMMIT = $(shell git rev-parse --short HEAD 2>/dev/null || echo none)
BUILD_DATE = $(shell date +%Y-%m-%dT%H:%M:%SZ 2>/dev/null || echo unknown)
LDFLAGS    = -trimpath -ldflags="-s -w \
	-X github.com/sankhya/terminal-separator/pkg/version.Version=$(VERSION) \
	-X github.com/sankhya/terminal-separator/pkg/version.Commit=$(GIT_COMMIT) \
	-X github.com/sankhya/terminal-separator/pkg/version.BuildDate=$(BUILD_DATE)"
MAIN       = ./cmd/terminal-separator

.PHONY: build build-windows build-linux build-darwin build-all test lint clean tidy

build:
	go build $(LDFLAGS) -o dist/terminal-separator$(shell go env GOEXE) $(MAIN)

build-windows:
	GOOS=windows GOARCH=amd64 go build $(LDFLAGS) -o dist/terminal-separator-windows-amd64.exe $(MAIN)

build-linux:
	GOOS=linux GOARCH=amd64 go build $(LDFLAGS) -o dist/terminal-separator-linux-amd64 $(MAIN)

build-darwin:
	GOOS=darwin GOARCH=arm64 go build $(LDFLAGS) -o dist/terminal-separator-darwin-arm64 $(MAIN)

build-all: build-windows build-linux build-darwin

test:
	go test -race -count=1 ./...

test-cover:
	go test -race -count=1 -coverprofile=coverage.out ./...
	go tool cover -html=coverage.out -o coverage.html

lint:
	golangci-lint run ./...

tidy:
	go mod tidy

clean:
	rm -rf dist/ coverage.out coverage.html
