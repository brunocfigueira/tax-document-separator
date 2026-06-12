package config

import (
	"testing"
)

func TestMissingRequired(t *testing.T) {
	tests := []struct {
		name     string
		cfg      Config
		wantMiss []string
	}{
		{
			name:     "all empty",
			cfg:      Config{},
			wantMiss: []string{"Prefixo", "Diretório Origem", "Nome Arquivo", "Diretório Download"},
		},
		{
			name:     "all filled",
			cfg:      Config{Prefix: "ABC", DirOrigem: "/tmp", NomeArquivo: "f.zip", DirDownload: "/dl"},
			wantMiss: nil,
		},
		{
			name:     "only prefix missing",
			cfg:      Config{DirOrigem: "/tmp", NomeArquivo: "f.zip", DirDownload: "/dl"},
			wantMiss: []string{"Prefixo"},
		},
		{
			name:     "only dirOrigem missing",
			cfg:      Config{Prefix: "ABC", NomeArquivo: "f.zip", DirDownload: "/dl"},
			wantMiss: []string{"Diretório Origem"},
		},
		{
			name:     "only nomeArquivo missing",
			cfg:      Config{Prefix: "ABC", DirOrigem: "/tmp", DirDownload: "/dl"},
			wantMiss: []string{"Nome Arquivo"},
		},
		{
			name:     "only dirDownload missing",
			cfg:      Config{Prefix: "ABC", DirOrigem: "/tmp", NomeArquivo: "f.zip"},
			wantMiss: []string{"Diretório Download"},
		},
		{
			name:     "prefix and download missing",
			cfg:      Config{DirOrigem: "/tmp", NomeArquivo: "f.zip"},
			wantMiss: []string{"Prefixo", "Diretório Download"},
		},
		{
			name:     "PoolThreads irrelevant",
			cfg:      Config{Prefix: "X", DirOrigem: "/a", NomeArquivo: "a.zip", DirDownload: "/b", PoolThreads: 0},
			wantMiss: nil,
		},
	}

	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			got := MissingRequired(tt.cfg)
			if len(got) != len(tt.wantMiss) {
				t.Fatalf("MissingRequired() = %v, want %v", got, tt.wantMiss)
			}
			for i, v := range got {
				if v != tt.wantMiss[i] {
					t.Errorf("index %d: got %q, want %q", i, v, tt.wantMiss[i])
				}
			}
		})
	}
}
