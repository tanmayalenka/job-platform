output "api_invoke_url" { value = aws_apigatewayv2_stage.prod.invoke_url }
output "api_id"         { value = aws_apigatewayv2_api.trigger.id }