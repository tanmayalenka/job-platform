variable "name_prefix"          { type = string }
variable "project_name"         { type = string }
variable "aws_region"           { type = string }

variable "service1_function_arn" { type = string }
variable "service2_function_arn" { type = string }
variable "service3_function_arn" { type = string }
variable "service4_function_arn" { type = string }
variable "notifier_function_arn" { type = string }

variable "sfn_role_arn"         { type = string }
variable "schedule_expression"  { type = string }
variable "schedule_input_job_id" { type = string }