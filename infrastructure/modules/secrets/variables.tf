variable "name_prefix"          { type = string }
variable "service1_api_endpoint" { type = string }
variable "service1_auth_key"    { type = string  sensitive = true }
variable "service2_api_endpoint" { type = string }
variable "service2_auth_key"    { type = string  sensitive = true }
variable "db_username"          { type = string }
variable "db_password"          { type = string  sensitive = true }
variable "db_name"              { type = string }