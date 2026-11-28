output "job_input_table_name"  { value = aws_dynamodb_table.job_input.name }
output "job_input_table_arn"   { value = aws_dynamodb_table.job_input.arn }
output "job_status_table_name" { value = aws_dynamodb_table.job_status.name }
output "job_status_table_arn"  { value = aws_dynamodb_table.job_status.arn }
output "s3_bucket_name"        { value = aws_s3_bucket.csv.bucket }
output "s3_bucket_arn"         { value = aws_s3_bucket.csv.arn }