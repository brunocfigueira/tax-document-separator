# BACKEND-CHANGES — Mudanças Requeridas no Separator

> Arquivo de rastreamento de dependências do CLI `terminal-separator` em relação ao backend `separator` (Spring Boot Java 21).
>
> Cada item lista: **motivo**, **endpoint/contrato esperado**, **status atual**, **prioridade**.

---

## [P0] Expor endpoint de health check

### Motivo
O CLI `terminal-separator` valida disponibilidade do serviço antes de iniciar qualquer operação de envio.
Sem health check, a única forma de detectar falha é tentar o POST e tratar erro de conexão — experiência ruim para o operador.

### Endpoint esperado
```
GET /actuator/health
```

### Contrato esperado
```json
{
  "status": "UP"
}
```
- HTTP 200 quando serviço saudável
- HTTP 503 (ou qualquer não-2xx) quando indisponível
- Timeout esperado pelo CLI: 3 segundos
- Sem autenticação (endpoint público para health probe)

### Implementação sugerida (Spring Boot)
Adicionar dependência se não presente:
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```
Em `application.yml`:
```yaml
management:
  endpoints:
    web:
      exposure:
        include: health
  endpoint:
    health:
      show-details: never
```

### Status atual
❌ Endpoint não existe. CLI assumirá "serviço disponível se POST responder" enquanto não implementado. Risco: mensagem de erro genérica para o operador.

---

## [P1] Incluir campo `dataInferencia` no payload de status

### Motivo
A tabela "Status" exibida pelo CLI inclui coluna "Data Inferência" conforme especificação acordada com o usuário.
Sem esse campo no response, a coluna ficará vazia — mas o CLI precisa saber se o campo existe ou não para tratar ausência graciosamente.

### Endpoint afetado
```
GET /api/v1/separation/{prefix}/status
```

### Contrato atual (presumido)
```json
{
  "prefix": "string",
  "status": "R|A|D|E",
  "message": "string",
  "totalFiles": 0,
  "timeSpent": 0,
  "createdAt": "2026-05-29T14:47:12",
  "updatedAt": "2026-05-29T15:34:21"
}
```

### Contrato esperado
```json
{
  "prefix": "string",
  "status": "R|A|D|E",
  "message": "string",
  "totalFiles": 0,
  "timeSpent": 0,
  "createdAt": "2026-05-29T14:47:12",
  "updatedAt": "2026-05-29T15:34:21",
  "inferenceAt": "2026-05-29T15:10:00"
}
```
- Campo `inferenceAt`: ISO-8601, nullable (ausente ou `null` quando Phase 2 não iniciou)
- CLI trata ausência do campo como `null` sem erro de deserialização

### Status atual
❓ Não confirmado se campo existe. Verificar no modelo `separation_status` — coluna `updated_at` de fase 2 pode servir.

---

## [P2] Confirmar contrato de erros 4xx/5xx

### Motivo
CLI traduz erros para PT-BR. Precisa de contrato consistente para parsear mensagem de erro da API.

### Contrato esperado (padronização)
```json
{
  "timestamp": "2026-05-29T14:47:12",
  "status": 409,
  "error": "Conflict",
  "message": "Separação já em andamento para o prefixo NFSE-MAIO",
  "path": "/api/v1/separation"
}
```

### Códigos relevantes para o CLI
| HTTP | Situação | Mensagem esperada |
|------|----------|-------------------|
| 409 | Separação já em `R` ou `A` | "Separação já em andamento para o prefixo X" |
| 404 | Prefix não encontrado | "Prefixo X não encontrado" |
| 400 | Prefix inválido | "Prefixo inválido: ..." |
| 500 | Erro interno | Qualquer mensagem — CLI mostra genérico PT-BR |

### Status atual
❓ Não confirmado. Verificar `GlobalExceptionHandler` no backend.

---

## Dívidas Técnicas Registradas

| ID | Dívida | Prioridade | Impacto se não resolvida |
|----|--------|------------|--------------------------|
| DT-01 | Credenciais AWS `test/test` hardcoded | Alta (Prod) | Não funciona em AWS real — precisa IAM role/profile/env vars |
| DT-02 | Backend sem `/actuator/health` | P0 (imediato) | CLI exibe erro genérico ao invés de mensagem amigável |
| DT-03 | Campo `inferenceAt` não confirmado no response | P1 | Coluna "Data Inferência" fica vazia na tabela |
| DT-04 | Contrato de erros 4xx não padronizado | P2 | CLI pode exibir mensagem em inglês ou JSON cru |
| DT-05 | Retry policy S3 usa default SDK (3 tentativas, exp backoff) | Baixa | Suficiente para LocalStack; revisar para prod |
| DT-06 | Colisão de nomes em zip aninhado usa `_copy_{HH-mm-ss-SSS}` | Baixa | Comportamento definido mas não validado com PO |
| DT-07 | Sem rotação automática de logs no CLI | Baixa | Operador limpa `logs/` manualmente |
| DT-08 | TUI sem suporte a terminal < 80 colunas | Baixa | Tabelas podem quebrar layout |

---

## Checklist de Validação Antes do Go-Live

- [ ] `GET /actuator/health` retorna 200 com `{"status":"UP"}`
- [ ] Campo `inferenceAt` (ou equivalente) presente no response de status
- [ ] Contrato de erros 4xx documentado e consistente
- [ ] Credenciais AWS substituídas por mecanismo seguro (prod)
- [ ] Testes de integração CLI↔Backend executados com LocalStack rodando
