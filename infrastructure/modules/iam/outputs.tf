output "service1_role_arn"    { value = aws_iam_role.lambda["service1"].arn }
output "service2_role_arn"    { value = aws_iam_role.lambda["service2"].arn }
output "service3_role_arn"    { value = aws_iam_role.lambda["service3"].arn }
output "service4_role_arn"    { value = aws_iam_role.lambda["service4"].arn }
output "notifier_role_arn"    { value = aws_iam_role.lambda["notifier"].arn }
output "trigger_api_role_arn" { value = aws_iam_role.lambda["trigger_api"].arn }
output "sfn_role_arn"         { value = aws_iam_role.sfn.arn }
output "lambda_logs_policy_arn" { value = aws_iam_policy.lambda_logs.arn }