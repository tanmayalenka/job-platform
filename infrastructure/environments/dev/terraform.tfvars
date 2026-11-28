aws_region   = "us-east-1"
environment  = "dev"
project_name = "job-platform"

vpc_cidr             = "10.20.0.0/16"
private_subnet_cidrs = ["10.20.10.0/24", "10.20.11.0/24"]

db_name              = "staging_db"
db_instance_class    = "db.t4g.small"
db_allocated_storage = 50
db_multi_az          = false
deletion_protection  = false

service1_api_endpoint = "https://api-dev.example.com/v1/records"
service2_api_endpoint = "https://api-dev.example.com/v1/csv"

ses_from_address     = "noreply-dev@yourdomain.com"
ses_notify_addresses = ["group-dev@yourdomain.com"]
alarm_email          = "ops-dev@yourdomain.com"

schedule_expression   = "cron(0 11 * * ? *)"
schedule_input_job_id = "daily-batch"