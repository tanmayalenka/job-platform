locals {
  name_prefix = "job-platform-${var.environment}"
}

data "aws_caller_identity" "current" {}

module "networking" {
  source                 = "../../modules/networking"
  name_prefix            = local.name_prefix
  aws_region             = var.aws_region
  vpc_cidr               = var.vpc_cidr
  private_subnet_cidrs   = var.private_subnet_cidrs
}

module "data" {
  source      = "../../modules/data"
  name_prefix = local.name_prefix
}

module "secrets" {
  source                = "../../modules/secrets"
  name_prefix           = local.name_prefix
  service1_api_endpoint = var.service1_api_endpoint
  service1_auth_key     = var.service1_auth_key
  service2_api_endpoint = var.service2_api_endpoint
  service2_auth_key     = var.service2_auth_key
  db_username           = var.db_username
  db_password           = var.db_password
  db_name               = var.db_name
}

module "database" {
  source              = "../../modules/database"
  name_prefix         = local.name_prefix
  aws_region          = var.aws_region
  subnet_ids          = module.networking.private_subnet_ids
  rds_sg_ids          = [module.networking.rds_sg_id]
  proxy_sg_ids        = [module.networking.rds_proxy_sg_id]
  rotation_sg_id      = module.networking.rotation_sg_id
  db_username         = var.db_username
  db_password         = var.db_password
  db_name             = var.db_name
  db_instance_class   = var.db_instance_class
  db_allocated_storage = var.db_allocated_storage
  db_multi_az         = var.db_multi_az
  deletion_protection = var.deletion_protection
  rds_secret_arn      = module.secrets.rds_secret_arn
  secrets_kms_key_arn = module.secrets.secrets_kms_key_arn
}

module "ses" {
  source       = "../../modules/ses"
  from_address = var.ses_from_address
  aws_region   = var.aws_region
  account_id   = data.aws_caller_identity.current.account_id
}

module "iam" {
  source                = "../../modules/iam"
  name_prefix           = local.name_prefix
  project_name          = "job-platform"
  aws_region            = var.aws_region
  account_id            = data.aws_caller_identity.current.account_id
  job_input_table_arn   = module.data.job_input_table_arn
  job_status_table_arn  = module.data.job_status_table_arn
  s3_bucket_arn         = module.data.s3_bucket_arn
  service1_secret_arn   = module.secrets.service1_secret_arn
  service2_secret_arn   = module.secrets.service2_secret_arn
  rds_secret_arn        = module.secrets.rds_secret_arn
  ses_send_policy_arn   = module.ses.send_policy_arn
}

module "compute" {
  source              = "../../modules/compute"
  name_prefix         = local.name_prefix
  aws_region          = var.aws_region
  subnet_ids          = module.networking.private_subnet_ids
  lambda_sg_id        = module.networking.lambda_sg_id

  service1_jar_path    = "${path.module}/../../../service1/target/service1-lambda.jar"
  service2_jar_path    = "${path.module}/../../../service2/target/service2-lambda.jar"
  service3_jar_path    = "${path.module}/../../../service3/target/service3-lambda.jar"
  service4_jar_path    = "${path.module}/../../../service4/target/service4-lambda.jar"
  notifier_jar_path    = "${path.module}/../../../notifier/target/notifier-lambda.jar"
  trigger_api_jar_path = "${path.module}/../../../trigger-api/target/trigger-api-lambda.jar"

  service1_role_arn    = module.iam.service1_role_arn
  service2_role_arn    = module.iam.service2_role_arn
  service3_role_arn    = module.iam.service3_role_arn
  service4_role_arn    = module.iam.service4_role_arn
  notifier_role_arn    = module.iam.notifier_role_arn
  trigger_api_role_arn = module.iam.trigger_api_role_arn

  env_common = {
    JOB_INPUT_TABLE     = module.data.job_input_table_name
    JOB_STATUS_TABLE    = module.data.job_status_table_name
    RDS_SECRET_NAME     = module.secrets.rds_secret_name
    RDS_DB_NAME         = var.db_name
    RDS_PROXY_ENDPOINT  = module.database.rds_proxy_endpoint
    AWS_REGION_OVERRIDE = var.aws_region
  }
  service1_api_secret_name = module.secrets.service1_secret_name
  service2_api_secret_name = module.secrets.service2_secret_name
  s3_bucket                = module.data.s3_bucket_name
  ses_from_address         = var.ses_from_address
  ses_notify_addresses     = join(",", var.ses_notify_addresses)
}

module "orchestration" {
  source                = "../../modules/orchestration"
  name_prefix           = local.name_prefix
  project_name          = "job-platform"
  aws_region            = var.aws_region
  sfn_role_arn          = module.iam.sfn_role_arn
  service1_function_arn = module.compute.service1_function_arn
  service2_function_arn = module.compute.service2_function_arn
  service3_function_arn = module.compute.service3_function_arn
  service4_function_arn = module.compute.service4_function_arn
  notifier_function_arn = module.compute.notifier_function_arn
  schedule_expression   = var.schedule_expression
  schedule_input_job_id = var.schedule_input_job_id
}

module "api" {
  source              = "../../modules/api"
  name_prefix         = local.name_prefix
  trigger_lambda_arn  = module.compute.trigger_api_function_arn
  trigger_lambda_name = module.compute.trigger_api_function_name
}

module "observability" {
  source               = "../../modules/observability"
  name_prefix          = local.name_prefix
  aws_region           = var.aws_region
  alarm_email          = var.alarm_email
  lambda_function_names = [
    module.compute.service1_function_name,
    module.compute.service2_function_name,
    module.compute.service3_function_name,
    module.compute.service4_function_name,
    module.compute.notifier_function_name,
    module.compute.trigger_api_function_name,
  ]
  state_machine_arn    = module.orchestration.state_machine_arn
}

module "db_bootstrap" {
  source                  = "../../modules/db-bootstrap"
  name_prefix             = local.name_prefix
  aws_region              = var.aws_region
  subnet_ids              = module.networking.private_subnet_ids
  lambda_sg_id            = module.networking.lambda_sg_id
  rds_secret_arn          = module.secrets.rds_secret_arn
  rds_secret_name         = module.secrets.rds_secret_name
  rds_proxy_endpoint      = module.database.rds_proxy_endpoint
  rds_db_name             = var.db_name
  lambda_logs_policy_arn  = module.iam.lambda_logs_policy_arn

  depends_on = [module.database, module.secrets]
}