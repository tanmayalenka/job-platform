variable "name_prefix"            { type = string }
variable "project_name"           { type = string }
variable "aws_region"             { type = string }
variable "account_id"             { type = string }

variable "job_input_table_arn"    { type = string }
variable "job_status_table_arn"   { type = string }
variable "s3_bucket_arn"          { type = string }
variable "service1_secret_arn"    { type = string }
variable "service2_secret_arn"    { type = string }
variable "rds_secret_arn"         { type = string }
variable "ses_send_policy_arn"    { type = string }