package config

import (
	"testing"
)

func TestValidate_Prefix(t *testing.T) {
	tests := []struct {
		name    string
		prefix  string
		wantErr bool
	}{
		{"valid lowercase", "abc123", false},
		{"valid uppercase", "AB225XO", false},
		{"valid max len 100", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", false},
		{"empty skipped", "", false},
		{"has space", "abc def", true},
		{"has dash", "abc-def", false},
		{"has underscore", "abc_def", false},
		{"dash and underscore", "TEST-FORCE_2026", false},
		{"too long", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", true},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			c := Config{Prefix: tt.prefix}
			errs := c.Validate()
			if (len(errs) > 0) != tt.wantErr {
				t.Errorf("Validate() errors = %v, wantErr %v", errs, tt.wantErr)
			}
		})
	}
}

func TestValidate_NomeArquivo(t *testing.T) {
	tests := []struct {
		name    string
		arquivo string
		wantErr bool
	}{
		{"valid simple", "notas.zip", false},
		{"valid with dash", "notas-maio-2026.zip", false},
		{"valid with underscore", "notas_maio_2026.zip", false},
		{"empty skipped", "", false},
		{"wrong extension", "notas.tar.gz", true},
		{"has space", "notas 2026.zip", true},
		{"no extension", "notas", true},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			c := Config{NomeArquivo: tt.arquivo}
			errs := c.Validate()
			if (len(errs) > 0) != tt.wantErr {
				t.Errorf("Validate() errors = %v, wantErr %v", errs, tt.wantErr)
			}
		})
	}
}

func TestEffectivePoolThreads(t *testing.T) {
	if DefaultConfig().EffectivePoolThreads() != 10 {
		t.Error("default should be 10")
	}
	c := Config{PoolThreads: 5}
	if c.EffectivePoolThreads() != 5 {
		t.Error("explicit value should be returned")
	}
	c2 := Config{PoolThreads: 0}
	if c2.EffectivePoolThreads() != 10 {
		t.Error("zero should fallback to 10")
	}
}
