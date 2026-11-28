resource "aws_kms_key" "secrets" {
  description         = "Secrets Manager CMK for ${var.name_prefix}"
  enable_key_rotation = true
}

resource "aws_secretsmanager_secret" "service1_api" {
  name       = "${var.name_prefix}/service1-api"
  kms_key_id = aws_kms_key.secrets.arn
}

resource "aws_secretsmanager_secret_version" "service1_api" {
  secret_id = aws_secretsmanager_secret.service1_api.id
  secret_string = jsonencode({
    endpoint = var.service1_api_endpoint
    auth_key = var.service1_auth_key
  })
}

resource "aws_secretsmanager_secret" "service2_api" {
  name       = "${var.name_prefix}/service2-api"
  kms_key_id = aws_kms_key.secrets.arn
}

resource "aws_secretsmanager_secret_version" "service2_api" {
  secret_id = aws_secretsmanager_secret.service2_api.id
  secret_string = jsonencode({
    endpoint = var.service2_api_endpoint
    auth_key = var.service2_auth_key
  })
}

# RDS secret — value is written by the database module once the instance exists
resource "aws_secretsmanager_secret" "rds" {
  name       = "${var.name_prefix}/rds-credentials"
  kms_key_id = aws_kms_key.secrets.arn
}