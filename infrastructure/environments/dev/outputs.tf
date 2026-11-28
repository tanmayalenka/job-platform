output "api_base_url"         { value = module.api.api_invoke_url }
output "state_machine_arn"    { value = module.orchestration.state_machine_arn }
output "s3_bucket"            { value = module.data.s3_bucket_name }
output "rds_proxy_endpoint"   { value = module.database.rds_proxy_endpoint }
output "rotation_lambda_arn"  { value = module.database.rotation_lambda_arn }
output "secret_names" {
  value = {
    service1_api = module.secrets.service1_secret_name
    service2_api = module.secrets.service2_secret_name
    rds          = module.secrets.rds_secret_name
  }
}
output "lambda_names" {
  value = {
    service1    = module.compute.service1_function_name
    service2    = module.compute.service2_function_name
    service3    = module.compute.service3_function_name
    service4    = module.compute.service4_function_name
    notifier    = module.compute.notifier_function_name
    trigger_api = module.compute.trigger_api_function_name
  }
}