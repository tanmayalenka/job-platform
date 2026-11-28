# --- Shared policies ---
data "aws_iam_policy_document" "lambda_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type = "Service"
      identifiers = ["lambda.amazonaws.com"]
    }
  }
}

resource "aws_iam_policy" "lambda_logs" {
  name = "${var.name_prefix}-lambda-logs"
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["logs:CreateLogGroup", "logs:CreateLogStream", "logs:PutLogEvents"]
      Resource = "arn:aws:logs:${var.aws_region}:${var.account_id}:*"
    }]
  })
}

data "aws_iam_policy_document" "ddb_rw" {
  statement {
    actions = [
      "dynamodb:GetItem", "dynamodb:PutItem", "dynamodb:UpdateItem",
      "dynamodb:Query", "dynamodb:Scan", "dynamodb:BatchWriteItem"
    ]
    resources = [
      var.job_input_table_arn,
      var.job_status_table_arn,
      "${var.job_status_table_arn}/index/*"
    ]
  }
}

data "aws_iam_policy_document" "vpc_lambda" {
  statement {
    actions = ["ec2:CreateNetworkInterface", "ec2:DescribeNetworkInterfaces",
               "ec2:DeleteNetworkInterface"]
    resources = ["*"]
  }
}

# Helper to build a Lambda role with attached policies
locals {
  role_specs = {
    service1 = {
      secrets    = [var.service1_secret_arn, var.rds_secret_arn]
      s3_get     = false
      s3_put     = false
      in_vpc     = true
      sfn_start  = false
      ses_send   = false
    }
    service2 = {
      secrets    = [var.service2_secret_arn, var.rds_secret_arn]
      s3_get     = false
      s3_put     = true
      in_vpc     = true
      sfn_start  = false
      ses_send   = false
    }
    service3 = {
      secrets    = [var.rds_secret_arn]
      s3_get     = true
      s3_put     = false
      in_vpc     = true
      sfn_start  = false
      ses_send   = false
    }
    service4 = {
      secrets    = [var.rds_secret_arn]
      s3_get     = false
      s3_put     = false
      in_vpc     = true
      sfn_start  = false
      ses_send   = false
    }
    notifier = {
      secrets    = []
      s3_get     = false
      s3_put     = false
      in_vpc     = false
      sfn_start  = false
      ses_send   = true
    }
    trigger_api = {
      secrets    = []
      s3_get     = false
      s3_put     = false
      in_vpc     = false
      sfn_start  = true
      ses_send   = false
    }
  }
}

resource "aws_iam_role" "lambda" {
  for_each           = local.role_specs
  name               = "${var.name_prefix}-${each.key}"
  assume_role_policy = data.aws_iam_policy_document.lambda_assume.json
}

resource "aws_iam_role_policy_attachment" "logs" {
  for_each   = local.role_specs
  role       = aws_iam_role.lambda[each.key].name
  policy_arn = aws_iam_policy.lambda_logs.arn
}

resource "aws_iam_role_policy_attachment" "ses" {
  for_each   = { for k, v in local.role_specs : k => v if v.ses_send }
  role       = aws_iam_role.lambda[each.key].name
  policy_arn = var.ses_send_policy_arn
}

resource "aws_iam_role_policy" "ddb" {
  for_each = { for k, v in local.role_specs : k => v if k != "notifier" }
  role     = aws_iam_role.lambda[each.key].id
  policy   = data.aws_iam_policy_document.ddb_rw.json
}

# Notifier: read-only on job_status
resource "aws_iam_role_policy" "notifier_ddb_read" {
  role = aws_iam_role.lambda["notifier"].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["dynamodb:Query", "dynamodb:GetItem"]
      Resource = [var.job_status_table_arn, "${var.job_status_table_arn}/index/*"]
    }]
  })
}

resource "aws_iam_role_policy" "secrets" {
  for_each = { for k, v in local.role_specs : k => v if length(v.secrets) > 0 }
  role     = aws_iam_role.lambda[each.key].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = "secretsmanager:GetSecretValue"
      Resource = each.value.secrets
    }]
  })
}

resource "aws_iam_role_policy" "s3_put" {
  for_each = { for k, v in local.role_specs : k => v if v.s3_put }
  role     = aws_iam_role.lambda[each.key].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["s3:PutObject", "s3:PutObjectTagging"]
      Resource = "${var.s3_bucket_arn}/*"
    }]
  })
}

resource "aws_iam_role_policy" "s3_get" {
  for_each = { for k, v in local.role_specs : k => v if v.s3_get }
  role     = aws_iam_role.lambda[each.key].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["s3:GetObject", "s3:GetObjectTagging"]
      Resource = "${var.s3_bucket_arn}/*"
    }]
  })
}

resource "aws_iam_role_policy" "vpc" {
  for_each = { for k, v in local.role_specs : k => v if v.in_vpc }
  role     = aws_iam_role.lambda[each.key].id
  policy   = data.aws_iam_policy_document.vpc_lambda.json
}

# Trigger-API: SFN StartExecution (deterministic ARN — no cycle)
resource "aws_iam_role_policy" "sfn_start" {
  role = aws_iam_role.lambda["trigger_api"].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["states:StartExecution"]
      Resource = "arn:aws:states:${var.aws_region}:${var.account_id}:stateMachine:${var.project_name}-JobOrchestrator"
    }, {
      Effect   = "Allow"
      Action   = ["states:DescribeExecution", "states:ListExecutions"]
      Resource = "*"
    }]
  })
}

# --- SFN role ---
data "aws_iam_policy_document" "sfn_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type = "Service"
      identifiers = ["states.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "sfn" {
  name               = "${var.name_prefix}-sfn"
  assume_role_policy = data.aws_iam_policy_document.sfn_assume.json
}

resource "aws_iam_role_policy" "sfn" {
  role = aws_iam_role.sfn.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["logs:CreateLogDelivery", "logs:GetLogDelivery", "logs:UpdateLogDelivery",
                  "logs:DeleteLogDelivery", "logs:ListLogDeliveries", "logs:PutResourcePolicy",
                  "logs:DescribeResourcePolicies", "logs:DescribeLogGroups"]
      Resource = "*"
    }]
  })
}