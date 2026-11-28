data "archive_file" "bootstrap" {
  type        = "zip"
  source_dir  = "${path.module}/files"
  output_path = "${path.module}/build/db-bootstrap.zip"
}

data "aws_iam_policy_document" "assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type = "Service"
      identifiers = ["lambda.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "bootstrap" {
  name               = "${var.name_prefix}-db-bootstrap"
  assume_role_policy = data.aws_iam_policy_document.assume.json
}

resource "aws_iam_role_policy_attachment" "logs" {
  role       = aws_iam_role.bootstrap.name
  policy_arn = var.lambda_logs_policy_arn
}

resource "aws_iam_role_policy" "bootstrap" {
  role = aws_iam_role.bootstrap.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = "secretsmanager:GetSecretValue"
        Resource = var.rds_secret_arn
      },
      {
        Effect   = "Allow"
        Action   = ["ec2:CreateNetworkInterface", "ec2:DescribeNetworkInterfaces",
                    "ec2:DeleteNetworkInterface"]
        Resource = "*"
      }
    ]
  })
}

resource "aws_lambda_function" "bootstrap" {
  function_name    = "${var.name_prefix}-db-bootstrap"
  role             = aws_iam_role.bootstrap.arn
  runtime          = "python3.12"
  architectures    = ["arm64"]
  handler          = "bootstrap.handler"
  filename         = data.archive_file.bootstrap.output_path
  source_code_hash = data.archive_file.bootstrap.output_base64sha256
  memory_size      = 256
  timeout          = 60

  environment {
    variables = {
      RDS_SECRET_NAME    = var.rds_secret_name
      RDS_DB_NAME        = var.rds_db_name
      RDS_PROXY_ENDPOINT = var.rds_proxy_endpoint
    }
  }

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [var.lambda_sg_id]
  }
}

data "aws_lambda_invocation" "apply" {
  function_name = aws_lambda_function.bootstrap.function_name
  input         = jsonencode({ action = "apply-schema" })
  depends_on    = [aws_lambda_function.bootstrap]
}