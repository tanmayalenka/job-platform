output "service1_secret_arn"  { value = aws_secretsmanager_secret.service1_api.arn }
output "service1_secret_name" { value = aws_secretsmanager_secret.service1_api.name }
output "service2_secret_arn"  { value = aws_secretsmanager_secret.service2_api.arn }
output "service2_secret_name" { value = aws_secretsmanager_secret.service2_api.name }
output "rds_secret_arn"       { value = aws_secretsmanager_secret.rds.arn }
output "rds_secret_name"      { value = aws_secretsmanager_secret.rds.name }
output "secrets_kms_key_arn"  { value = aws_kms_key.secrets.arn }