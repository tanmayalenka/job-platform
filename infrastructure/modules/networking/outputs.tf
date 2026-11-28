output "vpc_id"             { value = aws_vpc.main.id }
output "private_subnet_ids" { value = aws_subnet.private[*].id }
output "lambda_sg_id"       { value = aws_security_group.lambda.id }
output "rds_sg_id"          { value = aws_security_group.rds.id }
output "rds_proxy_sg_id"    { value = aws_security_group.rds_proxy.id }
output "rotation_sg_id"     { value = aws_security_group.rotation.id }