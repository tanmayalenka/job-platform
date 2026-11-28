output "from_identity_arn" { value = aws_ses_email_identity.from.arn }
output "send_policy_arn"   { value = aws_iam_policy.send.arn }