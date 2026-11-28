resource "random_id" "bucket_suffix" { byte_length = 4 }

resource "aws_dynamodb_table" "job_input" {
  name         = "job_input"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "jobId"
  range_key    = "serviceId"
  attribute {
    name = "jobId"
    type = "S"
  }
  attribute {
    name = "serviceId"
    type = "S"
  }
}

resource "aws_dynamodb_table" "job_status" {
  name         = "job_status"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "executionId"
  range_key    = "serviceId"

  attribute {
    name = "executionId"
    type = "S"
  }
  attribute {
    name = "serviceId"
    type = "S"
  }
  attribute {
    name = "jobId"
    type = "S"
  }
  attribute {
    name = "startedAt"
    type = "S"
  }

  global_secondary_index {
    name            = "jobId-startedAt-index"
    hash_key        = "jobId"
    range_key       = "startedAt"
    projection_type = "ALL"
  }

  point_in_time_recovery { enabled = true }
}

resource "aws_s3_bucket" "csv" {
  bucket = "${var.name_prefix}-csv-${random_id.bucket_suffix.hex}"
}

resource "aws_s3_bucket_versioning" "csv" {
  bucket = aws_s3_bucket.csv.id
  versioning_configuration { status = "Enabled" }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "csv" {
  bucket = aws_s3_bucket.csv.id
  rule {
    apply_server_side_encryption_by_default { sse_algorithm = "AES256" }
  }
}

resource "aws_s3_bucket_public_access_block" "csv" {
  bucket                  = aws_s3_bucket.csv.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_policy" "csv_tls" {
  bucket = aws_s3_bucket.csv.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "DenyNonTls"
      Effect    = "Deny"
      Principal = "*"
      Action    = "s3:*"
      Resource  = [aws_s3_bucket.csv.arn, "${aws_s3_bucket.csv.arn}/*"]
      Condition = { Bool = { "aws:SecureTransport" = "false" } }
    }]
  })
}

resource "aws_s3_bucket_lifecycle_configuration" "csv" {
  bucket = aws_s3_bucket.csv.id
  rule {
    id     = "archive-expire"
    status = "Enabled"
    filter {}
    transition {
      days = 30
      storage_class = "STANDARD_IA"
    }
    expiration { days = 365 }
    noncurrent_version_expiration { noncurrent_days = 30 }
  }
}