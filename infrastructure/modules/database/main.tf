# --- Subnets ---
resource "aws_db_subnet_group" "main" {
  name       = "${var.name_prefix}-db-subnets"
  subnet_ids = var.subnet_ids
}

# --- RDS ---
resource "aws_db_instance" "main" {
  identifier              = var.name_prefix
  engine                  = "mysql"
  engine_version          = "8.0"
  instance_class          = var.db_instance_class
  allocated_storage       = var.db_allocated_storage
  storage_type            = "gp3"
  storage_encrypted       = true

  db_name                 = var.db_name
  username                = var.db_username
  password                = var.db_password

  db_subnet_group_name    = aws_db_subnet_group.main.name
  vpc_security_group_ids  = var.rds_sg_ids
  publicly_accessible     = false
  multi_az                = var.db_multi_az
  backup_retention_period = 7
  skip_final_snapshot     = !var.deletion_protection
  deletion_protection     = var.deletion_protection
  performance_insights_enabled = true
}

# --- Populate secret with connection details ---
resource "aws_secretsmanager_secret_version" "rds" {
  secret_id = var.rds_secret_arn
  secret_string = jsonencode({
    username = var.db_username
    password = var.db_password
    engine   = "mysql"
    host     = aws_db_instance.main.address
    port     = 3306
    dbname   = var.db_name
  })
}

# --- RDS Proxy ---
data "aws_iam_policy_document" "proxy_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type = "Service"
      identifiers = ["rds.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "proxy" {
  name               = "${var.name_prefix}-rds-proxy"
  assume_role_policy = data.aws_iam_policy_document.proxy_assume.json
}

resource "aws_iam_role_policy" "proxy_secret" {
  role = aws_iam_role.proxy.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = "secretsmanager:GetSecretValue"
      Resource = var.rds_secret_arn
    }]
  })
}

resource "aws_db_proxy" "main" {
  name                   = "${var.name_prefix}-proxy"
  engine_family          = "MYSQL"
  role_arn               = aws_iam_role.proxy.arn
  vpc_subnet_ids         = var.subnet_ids
  vpc_security_group_ids = var.proxy_sg_ids
  require_tls            = true
  idle_client_timeout    = 1800

  auth {
    auth_scheme = "SECRETS"
    description = "RDS credentials from Secrets Manager"
    iam_auth    = "DISABLED"
    secret_arn  = var.rds_secret_arn
  }
}

resource "aws_db_proxy_default_target_group" "main" {
  db_proxy_name = aws_db_proxy.main.name
  connection_pool_config {
    max_connections_percent      = 100
    max_idle_connections_percent = 50
    connection_borrow_timeout    = 120
  }
}

resource "aws_db_proxy_target" "main" {
  db_proxy_name          = aws_db_proxy.main.name
  target_group_name      = aws_db_proxy_default_target_group.main.name
  db_instance_identifier = aws_db_instance.main.identifier
}

# --- 90-day rotation via AWS SAR template ---
resource "aws_serverlessapplicationrepository_cloudformation_stack" "rotation" {
  name           = "${var.name_prefix}-rds-rotation"
  application_id = "arn:aws:serverlessrepo:us-east-1:297356227824:applications/SecretsManagerRDSMySQLRotationSingleUser"

  parameters = {
    functionName        = "${var.name_prefix}-rds-rotation"
    vpcSubnetIds        = join(",", var.subnet_ids)
    vpcSecurityGroupIds = var.rotation_sg_id
    endpoint            = "https://secretsmanager.${var.aws_region}.amazonaws.com"
  }

  capabilities = ["CAPABILITY_IAM", "CAPABILITY_RESOURCE_POLICY"]
}

resource "aws_secretsmanager_secret_rotation" "rds" {
  secret_id           = var.rds_secret_arn
  rotation_lambda_arn = aws_serverlessapplicationrepository_cloudformation_stack.rotation.outputs.FunctionArn

  rotation_rules {
    automatically_after_days = 90
  }

  depends_on = [
    aws_secretsmanager_secret_version.rds,
    aws_db_proxy_target.main,
  ]
}