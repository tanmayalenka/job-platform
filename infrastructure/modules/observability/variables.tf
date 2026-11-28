variable "name_prefix"             { type = string }
variable "aws_region"              { type = string }
variable "alarm_email"             { type = string }
variable "lambda_function_names"   { type = list(string) }
variable "state_machine_arn"       { type = string }