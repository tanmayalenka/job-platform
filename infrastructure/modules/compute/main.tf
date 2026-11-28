locals {
  runtime     = "java17"
  arch        = ["arm64"]
  java_opts   = "-XX:+TieredCompilation -XX:TieredStopAtLevel=1"
}

# --- Service 1 ---
resource "aws_lambda_function" "service1" {
  function_name    = "${var.name_prefix}-service1"
  role             = var.service1_role_arn
  runtime          = local.runtime
  architectures    = local.arch
  handler          = "com.example.jobplatform.service1.Service1LambdaHandler::handleRequest"
  filename         = var.service1_jar_path
  source_code_hash = filebase64sha256(var.service1_jar_path)
  memory_size      = 1024
  timeout          = 300

  environment {
    variables = merge(var.env_common, {
      SERVICE1_API_SECRET = var.service1_api_secret_name
      JAVA_TOOL_OPTIONS   = local.java_opts
    })
  }

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [var.lambda_sg_id]
  }
}

# --- Service 2 ---
resource "aws_lambda_function" "service2" {
  function_name    = "${var.name_prefix}-service2"
  role             = var.service2_role_arn
  runtime          = local.runtime
  architectures    = local.arch
  handler          = "com.example.jobplatform.service2.Service2LambdaHandler::handleRequest"
  filename         = var.service2_jar_path
  source_code_hash = filebase64sha256(var.service2_jar_path)
  memory_size      = 1536
  timeout          = 600

  environment {
    variables = merge(var.env_common, {
      SERVICE2_API_SECRET = var.service2_api_secret_name
      S3_BUCKET           = var.s3_bucket
      JAVA_TOOL_OPTIONS   = local.java_opts
    })
  }

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [var.lambda_sg_id]
  }
}

# --- Service 3 ---
resource "aws_lambda_function" "service3" {
  function_name    = "${var.name_prefix}-service3"
  role             = var.service3_role_arn
  runtime          = local.runtime
  architectures    = local.arch
  handler          = "com.example.jobplatform.service3.Service3LambdaHandler::handleRequest"
  filename         = var.service3_jar_path
  source_code_hash = filebase64sha256(var.service3_jar_path)
  memory_size      = 1536
  timeout          = 600

  environment {
    variables = merge(var.env_common, {
      JAVA_TOOL_OPTIONS = local.java_opts
    })
  }

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [var.lambda_sg_id]
  }
}

# --- Service 4 ---
resource "aws_lambda_function" "service4" {
  function_name    = "${var.name_prefix}-service4"
  role             = var.service4_role_arn
  runtime          = local.runtime
  architectures    = local.arch
  handler          = "com.example.jobplatform.service4.Service4LambdaHandler::handleRequest"
  filename         = var.service4_jar_path
  source_code_hash = filebase64sha256(var.service4_jar_path)
  memory_size      = 1024
  timeout          = 300

  environment {
    variables = merge(var.env_common, {
      JAVA_TOOL_OPTIONS = local.java_opts
    })
  }

  vpc_config {
    subnet_ids         = var.subnet_ids
    security_group_ids = [var.lambda_sg_id]
  }
}

# --- Notifier (NO VPC) ---
resource "aws_lambda_function" "notifier" {
  function_name    = "${var.name_prefix}-notifier"
  role             = var.notifier_role_arn
  runtime          = local.runtime
  architectures    = local.arch
  handler          = "com.example.jobplatform.notifier.NotifierLambdaHandler::handleRequest"
  filename         = var.notifier_jar_path
  source_code_hash = filebase64sha256(var.notifier_jar_path)
  memory_size      = 512
  timeout          = 60

  environment {
    variables = {
      JOB_STATUS_TABLE       = var.env_common["JOB_STATUS_TABLE"]
      SES_FROM_ADDRESS       = var.ses_from_address
      SES_NOTIFY_ADDRESS     = var.ses_notify_addresses
      AWS_REGION_OVERRIDE    = var.aws_region
      SFN_STATE_MACHINE_ARN  = "arn:aws:states:${var.aws_region}:${data.aws_caller_identity.current.account_id}:stateMachine:${var.name_prefix}-JobOrchestrator"
      SPRING_PROFILES_ACTIVE = "notifier"
      JAVA_TOOL_OPTIONS      = local.java_opts
    }
  }
}

# --- Trigger-API (NO VPC) ---
resource "aws_lambda_function" "trigger_api" {
  function_name    = "${var.name_prefix}-trigger-api"
  role             = var.trigger_api_role_arn
  runtime          = local.runtime
  architectures    = local.arch
  handler          = "com.example.jobplatform.trigger.StreamLambdaHandler::handleRequest"
  filename         = var.trigger_api_jar_path
  source_code_hash = filebase64sha256(var.trigger_api_jar_path)
  memory_size      = 1024
  timeout          = 30

  environment {
    variables = {
      JOB_INPUT_TABLE        = var.env_common["JOB_INPUT_TABLE"]
      JOB_STATUS_TABLE       = var.env_common["JOB_STATUS_TABLE"]
      SFN_STATE_MACHINE_ARN  = "arn:aws:states:${var.aws_region}:${data.aws_caller_identity.current.account_id}:stateMachine:${var.name_prefix}-JobOrchestrator"
      AWS_REGION_OVERRIDE    = var.aws_region
      SPRING_PROFILES_ACTIVE = "trigger-api"
      JAVA_TOOL_OPTIONS      = local.java_opts
    }
  }
}

data "aws_caller_identity" "current" {}