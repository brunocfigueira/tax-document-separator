#!/bin/bash
set -euo pipefail

BUCKET_NAME="${APP_S3_BUCKET:-xml-bucket}"
DLQ_NAME="${APP_SQS_DLQ_NAME:-xml-separator-dlq}"
QUEUE_NAME="${APP_SQS_QUEUE_NAME:-xml-separator-queue}"
AWS_REGION="${APP_AWS_REGION:-us-east-1}"

echo "🪣 Criando bucket S3: ${BUCKET_NAME}"
awslocal s3 mb "s3://${BUCKET_NAME}" --region "${AWS_REGION}" || true

if awslocal s3api head-bucket --bucket "${BUCKET_NAME}" >/dev/null 2>&1; then
    echo "✅ Bucket S3 criado com sucesso!"
else
    echo "❌ Erro ao criar bucket S3: ${BUCKET_NAME}"
    exit 1
fi

echo "🔧 Configurando CORS no bucket..."
awslocal s3api put-bucket-cors \
  --bucket "${BUCKET_NAME}" \
  --cors-configuration '{
    "CORSRules": [
      {
        "AllowedOrigins": ["*"],
        "AllowedMethods": ["GET", "PUT", "POST", "DELETE", "HEAD"],
        "AllowedHeaders": ["*"],
        "MaxAgeSeconds": 3000
      }
    ]
  }' \
  --region "${AWS_REGION}"

echo "[init-aws] criando fila DLQ ${DLQ_NAME}..."
awslocal sqs create-queue --queue-name "${DLQ_NAME}" \
  --attributes MessageRetentionPeriod=1209600 || true

DLQ_URL=$(awslocal sqs get-queue-url --queue-name "${DLQ_NAME}" --query QueueUrl --output text)
DLQ_ARN=$(awslocal sqs get-queue-attributes \
  --queue-url "${DLQ_URL}" \
  --attribute-names QueueArn \
  --query Attributes.QueueArn \
  --output text)

echo "[init-aws] criando fila principal ${QUEUE_NAME}..."
REDRIVE_POLICY=$(printf '{"deadLetterTargetArn":"%s","maxReceiveCount":"3"}' "${DLQ_ARN}")
awslocal sqs create-queue --queue-name "${QUEUE_NAME}" \
  --attributes VisibilityTimeout=300 RedrivePolicy="${REDRIVE_POLICY}" || true

echo "📋 Buckets S3 disponíveis:"
awslocal s3 ls

echo "📋 Filas SQS disponíveis:"
awslocal sqs list-queues --query 'QueueUrls[]' --output text || true

echo "[init-aws] bootstrap LocalStack concluído."
