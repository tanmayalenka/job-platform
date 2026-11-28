terraform {
  backend "s3" {
    bucket       = "job-platform-tfstate-111122223333"        # ← paste from bootstrap
    key          = "job-platform/envs/dev/terraform.tfstate"
    region       = "us-east-1"
    encrypt      = true
    kms_key_id   = "arn:aws:kms:us-east-1:111122223333:key/…"  # ← paste from bootstrap
    use_lockfile = true
  }
}