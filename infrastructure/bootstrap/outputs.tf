output "state_bucket" { value = aws_s3_bucket.state.bucket }
output "kms_key_arn"  { value = aws_kms_key.state.arn }
output "kms_key_id"   { value = aws_kms_key.state.key_id }