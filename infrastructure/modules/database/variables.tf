variable "name_prefix"            { type = string }
variable "aws_region"             { type = string }
variable "subnet_ids"             { type = list(string) }
variable "rds_sg_ids"             { type = list(string) }
variable "proxy_sg_ids"           { type = list(string) }
variable "rotation_sg_id"         { type = string }

variable "db_username"            { type = string }
variable "db_password"            {
  type = string
  sensitive = true
}
variable "db_name"                { type = string }
variable "db_instance_class"      { type = string }
variable "db_allocated_storage"   { type = number }
variable "db_multi_az"            { type = bool }
variable "deletion_protection"    { type = bool }

variable "rds_secret_arn"         { type = string }
variable "secrets_kms_key_arn"    { type = string }