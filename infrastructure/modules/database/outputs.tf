output "rds_instance_address" { value = aws_db_instance.main.address }
output "rds_proxy_endpoint"   { value = aws_db_proxy.main.endpoint }
output "rotation_lambda_arn"  { value = aws_serverlessapplicationrepository_cloudformation_stack.rotation.outputs.FunctionArn }