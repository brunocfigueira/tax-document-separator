package config

// MissingRequired returns PT-BR names of required fields that are empty.
// Required: Prefixo, DirOrigem, NomeArquivo, DirDownload.
func MissingRequired(c Config) []string {
	var missing []string
	if c.Prefix == "" {
		missing = append(missing, "Prefixo")
	}
	if c.DirOrigem == "" {
		missing = append(missing, "Diretório Origem")
	}
	if c.NomeArquivo == "" {
		missing = append(missing, "Nome Arquivo")
	}
	if c.DirDownload == "" {
		missing = append(missing, "Diretório Download")
	}
	return missing
}
