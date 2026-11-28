variable "name_prefix"          { type = string }
variable "aws_region"           { type = string }
variable "subnet_ids"           { type = list(string) }
variable "lambda_sg_id"         { type = string }

variable "service1_jar_path"    { type = string }
variable "service2_jar_path"    { type = string }
variable "service3_jar_path"    { type = string }
variable "service4_jar_path"    { type = string }
variable "notifier_jar_path"    { type = string }
variable "trigger_api_jar_path" { type = string }

variable "service1_role_arn"    { type = string }
variable "service2_role_arn"    { type = string }
variable "service3_role_arn"    { type = string }
variable "service4_role_arn"    { type = string }
variable "notifier_role_arn"    { type = string }
variable "trigger_api_role_arn" { type = string }

variable "env_common" {
  type = map(string)
}

variable "service1_api_secret_name" { type = string }
variable "service2_api_secret_name" { type = string }
variable "s3_bucket"                { type = string }
variable "ses_from_address"         { type = string }
variable "ses_notify_addresses"     { type = string }