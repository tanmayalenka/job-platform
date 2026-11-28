# SFN role must be able to invoke the Lambdas.
resource "aws_iam_role_policy" "sfn_invoke" {
  role = split("/", var.sfn_role_arn)[1]
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "lambda:InvokeFunction"
      Resource = [
        var.service1_function_arn,
        var.service2_function_arn,
        var.service3_function_arn,
        var.service4_function_arn,
        var.notifier_function_arn,
      ]
    }]
  })
}

resource "aws_cloudwatch_log_group" "sfn" {
  name              = "/aws/states/${var.project_name}-JobOrchestrator"
  retention_in_days = 30
}

resource "aws_sfn_state_machine" "main" {
  name     = "${var.project_name}-JobOrchestrator"
  role_arn = var.sfn_role_arn
  type     = "STANDARD"

  definition = templatefile("${path.module}/files/job-orchestrator.json", {
    Service1FunctionArn = var.service1_function_arn
    Service2FunctionArn = var.service2_function_arn
    Service3FunctionArn = var.service3_function_arn
    Service4FunctionArn = var.service4_function_arn
    NotifierFunctionArn = var.notifier_function_arn
  })

  logging {
    level                  = "ALL"
    include_execution_data = true
    destination            = "arn:aws:logs:${var.aws_region}:${data.aws_caller_identity.current.account_id}:log-group:${aws_cloudwatch_log_group.sfn.name}"
  }
}

# --- EventBridge Scheduler ---
data "aws_iam_policy_document" "scheduler_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals { type = "Service"  identifiers = ["scheduler.amazonaws.com"] }
  }
}

resource "aws_iam_role" "scheduler" {
  name               = "${var.name_prefix}-scheduler"
  assume_role_policy = data.aws_iam_policy_document.scheduler_assume.json
}

resource "aws_iam_role_policy" "scheduler_start" {
  role = aws_iam_role.scheduler.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["states:StartExecution"]
      Resource = aws_sfn_state_machine.main.arn
    }]
  })
}

resource "aws_scheduler_schedule" "daily" {
  name       = "${var.name_prefix}-daily"
  group_name = "default"

  flexible_time_window { mode = "OFF" }
  schedule_expression = var.schedule_expression

  target {
    arn      = aws_sfn_state_machine.main.arn
    role_arn = aws_iam_role.scheduler.arn

    input = jsonencode({
      executionId = "scheduled-${var.name_prefix}"
      jobId       = var.schedule_input_job_id
      services    = ["SERVICE_1", "SERVICE_2", "SERVICE_3", "SERVICE_4"]
    })
  }
}

data "aws_caller_identity" "current" {}