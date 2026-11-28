terraform {
  backend "s3" {
    bucket       = "job-platform-tfstate-111122223333" # ← paste from bootstrap
    key          = "job-platform/envs/dev/terraform.tfstate"
    region       = "us-east-1"
    encrypt      = true
    use_lockfile = true
  }
}