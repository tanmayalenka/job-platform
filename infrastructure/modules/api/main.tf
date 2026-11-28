resource "aws_apigatewayv2_api" "trigger" {
  name          = "${var.name_prefix}-trigger-api"
  protocol_type = "HTTP"

  cors_configuration {
    allow_origins = ["*"]
    allow_methods = ["GET", "POST", "OPTIONS"]
    allow_headers = ["content-type", "authorization", "x-amz-date", "x-amz-security-token"]
  }
}

resource "aws_apigatewayv2_integration" "trigger" {
  api_id                 = aws_apigatewayv2_api.trigger.id
  integration_type       = "AWS_PROXY"
  integration_uri        = var.trigger_lambda_arn
  payload_format_version = "2.0"
  timeout_milliseconds   = 29000
}

locals {
  routes = {
    trigger        = "POST /api/v1/jobs/{jobId}/trigger"
    list_jobs      = "GET /api/v1/jobs"
    get_job        = "GET /api/v1/jobs/{jobId}"
    get_execution  = "GET /api/v1/jobs/executions/{executionId}"
  }
}

resource "aws_apigatewayv2_route" "routes" {
  for_each           = local.routes
  api_id             = aws_apigatewayv2_api.trigger.id
  route_key          = each.value
  target             = "integrations/${aws_apigatewayv2_integration.trigger.id}"
  authorization_type = "AWS_IAM"
}

resource "aws_apigatewayv2_stage" "prod" {
  api_id      = aws_apigatewayv2_api.trigger.id
  name        = "prod"
  auto_deploy = true
  default_route_settings {
    throttling_burst_limit = 50
    throttling_rate_limit  = 25
  }
}

resource "aws_lambda_permission" "apigw" {
  statement_id  = "AllowAPIGatewayInvoke"
  action        = "lambda:InvokeFunction"
  function_name = var.trigger_lambda_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.trigger.execution_arn}/*/*"
}