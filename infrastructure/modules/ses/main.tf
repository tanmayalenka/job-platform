resource "aws_ses_email_identity" "from" { email = var.from_address }

data "aws_iam_policy_document" "send" {
  statement {
    sid     = "SendFromVerifiedIdentity"
    actions = ["ses:SendEmail", "ses:SendRawEmail"]
    resources = [
      "arn:aws:ses:${var.aws_region}:${var.account_id}:identity/${var.from_address}"
    ]
  }
}

resource "aws_iam_policy" "send" {
  name   = "ses-send-${replace(var.from_address, "/[^a-zA-Z0-9]/", "-")}"
  policy = data.aws_iam_policy_document.send.json
}