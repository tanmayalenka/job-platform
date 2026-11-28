variable "aws_region" { type = string }
variable "environment" { type = string }
variable "project_name" { type = string }

variable "vpc_cidr" { type = string }
variable "private_subnet_cidrs" { type = list(string) }

variable "db_username" {
  type      = string
  sensitive = true
}
variable "db_password" {
  type      = string
  sensitive = true
}
variable "db_name" { type = string }
variable "db_instance_class" { type = string }
variable "db_allocated_storage" { type = number }
variable "db_multi_az" { type = bool }
variable "deletion_protection" { type = bool }

variable "service1_api_endpoint" { type = string }
variable "service1_auth_key" {
  type      = string
  sensitive = true
}
variable "service2_api_endpoint" { type = string }
variable "service2_auth_key" {
  type      = string
  sensitive = true
}

variable "ses_from_address" { type = string }
variable "ses_notify_addresses" { type = list(string) }
variable "alarm_email" { type = string }

variable "schedule_expression" { type = string }
variable "schedule_input_job_id" { type = string }
