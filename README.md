# Job Platform

Serverless data ingestion and job orchestration platform on AWS.

Orchestrates 36 daily jobs across four chained services using Step Functions,
scheduled via EventBridge Scheduler at 11:00 UTC, with manual triggering through
an API Gateway HTTP API. Provisioned end-to-end with Terraform across three
isolated environments: **dev**, **staging**, and **prod**.

---

## Table of Contents

1. [Architecture](#architecture)
2. [Repository structure](#repository-structure)
3. [Prerequisites](#prerequisites)
4. [Configuration reference](#configuration-reference)
5. [Build](#build)
6. [Deployment runbook](#deployment-runbook)
    - [First-time bootstrap](#1-first-time-bootstrap-one-per-aws-account)
    - [Deploy dev](#2-deploy-dev)
    - [Deploy staging](#3-deploy-staging)
    - [Deploy prod](#4-deploy-prod)
7. [Operations runbook](#operations-runbook)
    - [Trigger a job manually](#trigger-a-job-manually)
    - [Check execution status](#check-execution-status)
    - [Seed job definitions](#seed-job-definitions)
    - [Rotate RDS credentials on demand](#rotate-rds-credentials-on-demand)
    - [Inspect CloudWatch logs](#inspect-cloudwatch-logs)
    - [Recover from a failed execution](#recover-from-a-failed-execution)
8. [Promotion flow](#promotion-flow)
9. [Secrets management](#secrets-management)
10. [Database](#database)
11. [API reference](#api-reference)
12. [Troubleshooting](#troubleshooting)
13. [Cost notes](#cost-notes)
14. [Appendix — schema and payloads](#appendix)

---

## Architecture

```
                       ┌─────────────────────────┐
                       │  EventBridge Scheduler  │
                       │  cron(0 11 * * ? *)     │
                       └────────────┬────────────┘
                                    │
                                    ▼
                       ┌─────────────────────────┐
                       │   Step Functions        │
                       │   JobOrchestrator       │
                       │  (Retry ×3, Catch)      │
                       └──┬──┬──┬──┬──┬──────────┘
                          │  │  │  │  │
              ┌───────────┘  │  │  │  └──────────────┐
              ▼              ▼  ▼  ▼                 ▼
      ┌────────────┐ ┌────────────┐ ┌────────────┐ ┌─────────┐
      │ Service 1  │ │ Service 2  │ │ Service 3  │ │ Service4│
      │  API→RDS   │ │  API→S3    │ │  S3→RDS    │ │ RDS→RDS │
      └─────┬──────┘ └─────┬──────┘ └─────┬──────┘ └────┬────┘
            │              │              │              │
            ▼              ▼              ▼              ▼
      ┌─────────────────────────────────────────────────────┐
      │        DynamoDB (job_input, job_status)             │
      │        S3 (CSV files)                               │
      │        RDS MySQL via RDS Proxy                      │
      │        Secrets Manager (API keys, RDS creds)        │
      └─────────────────────────────────────────────────────┘

              ┌───────────────────────────┐
              │     Notifier Lambda       │
              │   SES success / failure   │
              └───────────────────────────┘

              ┌───────────────────────────┐
              │  API Gateway HTTP API     │
              │  SigV4 → Trigger Lambda   │
              └───────────────────────────┘

              ┌───────────────────────────┐
              │  CloudWatch alarms → SNS  │
              └───────────────────────────┘
```

**Service chain:**

| # | Service | Responsibility |
|---|---|---|
| 1 | **Service 1** | Paginated external API → `staging_table_1` (RDS). Loops until empty; advances date range |
| 2 | **Service 2** | CSV external API → S3 with `year=YYYY/month=MM/day=DD/` partitions |
| 3 | **Service 3** | S3 CSV → `staging_table_2` (RDS). Skips if Service 2 not `SUCCESS` |
| 4 | **Service 4** | `staging_table_2` → `main_table` (RDS), clears staging. Skips if Service 3 not `SUCCESS` |

**Cross-cutting:**

| Component | Purpose |
|---|---|
| **Step Functions** | Orchestration, retry ×3 with backoff, catch on failure |
| **Notifier Lambda** | SES email on success or failure |
| **EventBridge Scheduler** | Daily 11:00 UTC trigger |
| **API Gateway + Trigger Lambda** | On-demand trigger + status queries (SigV4) |
| **Secrets Manager** | API keys + RDS credentials, rotated every 90 days |
| **RDS Proxy** | Connection multiplexing, TLS, credentials read from Secrets Manager |
| **CloudWatch** | Logs + alarms → SNS |

---

## Repository structure

```
job-platform/
├── pom.xml                          # Parent POM
├── README.md                        # This file
│
├── common/                          # Shared code: models, repos, secrets, datasource
├── service1/                        # Paginated API → RDS staging
├── service2/                        # CSV API → S3
├── service3/                        # S3 → RDS staging
├── service4/                        # RDS staging → main table
├── notifier/                        # SES success / failure emails
├── trigger-api/                     # API Gateway → Spring MVC → Step Functions
│
├── statemachine/
│   └── job-orchestrator.json        # State machine definition (templatefile)
│
└── infrastructure/
    ├── bootstrap/                   # S3 + KMS for Terraform state (one-time)
    │   ├── versions.tf
    │   ├── variables.tf
    │   ├── main.tf
    │   └── outputs.tf
    │
    ├── modules/                     # Reusable modules (no backends, no providers)
    │   ├── networking/
    │   ├── data/
    │   ├── secrets/
    │   ├── database/                # RDS + Proxy + 90-day rotation
    │   ├── ses/
    │   ├── iam/
    │   ├── compute/
    │   ├── orchestration/
    │   ├── api/
    │   ├── observability/
    │   └── db-bootstrap/
    │
    └── environments/
        ├── dev/
        │   ├── backend.tf
        │   ├── versions.tf
        │   ├── variables.tf
        │   ├── main.tf
        │   ├── outputs.tf
        │   ├── terraform.tfvars
        │   ├── secrets.auto.tfvars  # GITIGNORED
        │   └── .terraform.lock.hcl  # COMMITTED
        ├── staging/
        └── prod/
```

**Rules:**

| Layer | Contains | Does NOT contain |
|---|---|---|
| `bootstrap/` | State bucket + KMS key | Application resources |
| `modules/<name>/` | Resource definitions, variables, outputs | Backends, providers, tfvars |
| `environments/<env>/` | Backend, providers, variables, module wiring, tfvars | Resource definitions |

---

## Prerequisites

| Tool | Version | Notes |
|---|---|---|
| **Terraform** | ≥ 1.11.0 | `use_lockfile = true` requires 1.11+ |
| **Java** | 17 | `maven.compiler.release=17` |
| **Maven** | 3.9+ | Multi-module build |
| **AWS CLI** | v2 | For verification and manual rotation |
| **Python** | 3.12 | For the DB bootstrap Lambda's `pymysql` install |
| **Docker** | Latest | For Testcontainers during tests |
| **AWS credentials** | — | `aws sts get-caller-identity` must return the target account |

AWS account must have:
- Permissions to create VPC, RDS, Lambda, DynamoDB, S3, Secrets Manager, Step Functions, EventBridge, API Gateway, CloudWatch, IAM, SES
- SES identities verified (or sandbox mode + verified recipients)
- The SAR application `SecretsManagerRDSMySQLRotationSingleUser` subscribable

---

## Configuration reference

All non-secret values live in `environments/<env>/terraform.tfvars`. Values that vary per environment:

| Variable | dev | staging | prod |
|---|---|---|---|
| `environment` | `dev` | `staging` | `prod` |
| `vpc_cidr` | `10.20.0.0/16` | `10.21.0.0/16` | `10.22.0.0/16` |
| `db_instance_class` | `db.t4g.small` | `db.t4g.medium` | `db.r6g.xlarge` |
| `db_allocated_storage` | 50 | 100 | 500 |
| `db_multi_az` | `false` | `true` | `true` |
| `deletion_protection` | `false` | `true` | `true` |
| API endpoints | `*-dev.*` | `*-staging.*` | `api.*` |
| SES addresses | `*-dev@` | `*-staging@` | prod |
| `backend.tf` `key` | `envs/dev/terraform.tfstate` | `envs/staging/…` | `envs/prod/…` |

**Secrets (never in `terraform.tfvars`):**

| Variable | Storage |
|---|---|
| `db_username` | `secrets.auto.tfvars` (local) / `TF_VAR_db_username` (CI) / Secrets Manager (prod) |
| `db_password` | Same |
| `service1_auth_key` | Same |
| `service2_auth_key` | Same |

---

## Build

```bash
# 1. Install parent POM
mvn -N install

# 2. Build + test all modules
mvn clean verify

# 3. Package Lambda JARs (skip tests on rebuild)
mvn clean package -DskipTests
```

**Outputs (uploaded by Terraform):**

```
common/target/common-1.0.0-SNAPSHOT.jar          # library only, not deployed
service1/target/service1-lambda.jar
service2/target/service2-lambda.jar
service3/target/service3-lambda.jar
service4/target/service4-lambda.jar
notifier/target/notifier-lambda.jar
trigger-api/target/trigger-api-lambda.jar
```

Install DB bootstrap Lambda dependencies **once** before first apply:

```bash
cd infrastructure/modules/db-bootstrap/files
pip install -r requirements.txt -t .
cd ../../..
```

Commit `terraform.lock.hcl` in each environment directory. **Do not** commit `secrets.auto.tfvars`, `terraform.tfstate*`, `.terraform/`, or `modules/db-bootstrap/files/pymysql/` (add to `.gitignore`).

---

## Deployment runbook

### 1. First-time bootstrap (one per AWS account)

**Once per AWS account.** Creates the state bucket + KMS key. Uses **local state** (backed up manually to 1Password / secure vault).

```bash
cd infrastructure/bootstrap
terraform init

# Globally-unique bucket name
BUCKET="job-platform-tfstate-$(aws sts get-caller-identity --query Account --output text)"
terraform apply -var="state_bucket_name=$BUCKET"

# Capture for the next step
terraform output state_bucket
terraform output kms_key_arn
terraform output kms_key_id
```

**Paste** `state_bucket` and `kms_key_arn` into every environment's `backend.tf`:

```hcl
terraform {
  backend "s3" {
    bucket       = "<state_bucket output>"
    key          = "job-platform/envs/dev/terraform.tfstate"   # ← per env
    region       = "us-east-1"
    encrypt      = true
    kms_key_id   = "<kms_key_arn output>"
    use_lockfile = true
  }
}
```

Back up `infrastructure/bootstrap/terraform.tfstate` to a secure location. Do **not** commit it.

### 2. Deploy dev

```bash
cd infrastructure/environments/dev

# Secrets (local dev only — never commit)
cat > secrets.auto.tfvars <<EOF
db_username       = "jobadmin"
db_password       = "REPLACE_STRONG_PASSWORD"
service1_auth_key = "REPLACE"
service2_auth_key = "REPLACE"
EOF

terraform init
terraform plan
terraform apply
```

Post-apply verification:

```bash
terraform output api_base_url
terraform output lambda_names
terraform output rotation_lambda_arn
```

Smoke test — trigger a job:

```bash
API_URL=$(terraform output -raw api_base_url)
curl --aws-sigv4 "aws:amz:us-east-1:execute-api" \
     --user "$AWS_ACCESS_KEY_ID:$AWS_SECRET_ACCESS_KEY" \
     -X POST "$API_URL/api/v1/jobs/daily-batch/trigger" \
     -H "Content-Type: application/json" -d '{}'
```

### 3. Deploy staging

```bash
cd ../staging

# CI: secrets from pipeline variables
export TF_VAR_db_password="$STAGING_DB_PASSWORD"
export TF_VAR_service1_auth_key="$STAGING_SVC1_KEY"
export TF_VAR_service2_auth_key="$STAGING_SVC2_KEY"

terraform init
terraform plan
terraform apply
```

### 4. Deploy prod

**Always save the plan** — review, then apply the saved file:

```bash
cd ../prod
export TF_VAR_db_password="..."           # from CI secret store
export TF_VAR_service1_auth_key="..."
export TF_VAR_service2_auth_key="..."

terraform init
terraform plan -out=prod.tfplan -input=false
# ── REVIEW prod.tfplan ──
terraform apply prod.tfplan
```

For the first prod apply, expect SES to be in sandbox mode. Verify the sender identity via email before expecting successful sends.

---

## Operations runbook

### Trigger a job manually

Requires SigV4 signing. Both methods below work:

```bash
API_URL=https://<api-id>.execute-api.us-east-1.amazonaws.com/prod

# curl
curl --aws-sigv4 "aws:amz:us-east-1:execute-api" \
     --user "$AWS_ACCESS_KEY_ID:$AWS_SECRET_ACCESS_KEY" \
     -X POST "$API_URL/api/v1/jobs/{jobId}/trigger" \
     -H "Content-Type: application/json" \
     -d '{
           "dateFrom": "2024-11-01",
           "dateTo":   "2024-11-27",
           "pageSize": 500,
           "services": ["SERVICE_1","SERVICE_2","SERVICE_3","SERVICE_4"]
         }'

# AWS CLI (simpler)
aws apigatewayv2 --region us-east-1  # not available
# Instead, use awscurl:
pip install awscurl
awscurl -X POST "$API_URL/api/v1/jobs/{jobId}/trigger" \
        -H "Content-Type: application/json" \
        -d '{}' --service execute-api --region us-east-1
```

Response:

```json
{
  "executionId": "customer-sync-2024-11-27-a1b2c3d4",
  "executionArn": "arn:aws:states:us-east-1:...:execution:JobOrchestrator:...",
  "jobId": "customer-sync",
  "startedAt": "2024-11-27T11:00:00Z",
  "status": "STARTED"
}
```

Pass `"dryRun": true` to validate inputs without starting the state machine.

### Check execution status

```bash
# From the API
awscurl "$API_URL/api/v1/jobs/executions/customer-sync-2024-11-27-a1b2c3d4" \
        --service execute-api --region us-east-1

# Or from Step Functions directly
aws stepfunctions describe-execution \
  --execution-arn <executionArn> \
  --query '{status:status,startDate:startDate,stopDate:stopDate}'

# List recent executions
aws stepfunctions list-executions \
  --state-machine-arn $(terraform output -raw state_machine_arn) \
  --max-items 10 \
  --query 'executions[].[name,status,startDate]' --output table
```

Expected response for a completed run:

```json
{
  "executionId": "customer-sync-2024-11-27-a1b2c3d4",
  "jobId": "customer-sync",
  "overallStatus": "SUCCESS",
  "startedAt": "2024-11-27T11:00:00Z",
  "completedAt": "2024-11-27T11:15:30Z",
  "services": [
    {"serviceId":"SERVICE_1","status":"SUCCESS","recordsProcessed":12500,...},
    {"serviceId":"SERVICE_2","status":"SUCCESS","s3Url":"s3://...",...},
    {"serviceId":"SERVICE_3","status":"SUCCESS","recordsProcessed":5000,...},
    {"serviceId":"SERVICE_4","status":"SUCCESS","recordsProcessed":5000,...}
  ]
}
```

### Seed job definitions

Each job definition is a `(jobId, serviceId)` pair in the `job_input` table. Seed at least one `jobId` before triggering:

```bash
for SVC in SERVICE_1 SERVICE_2 SERVICE_3 SERVICE_4; do
  aws dynamodb put-item --table-name job_input --item '{
    "jobId":     {"S": "customer-sync"},
    "serviceId": {"S": "'"$SVC"'"},
    "dateFrom":  {"S": "2024-11-01"},
    "dateTo":    {"S": "2024-11-02"},
    "pageSize":  {"N": "500"},
    "updatedAt": {"S": "2024-11-27T00:00:00Z"}
  }'
done
```

### Rotate RDS credentials on demand

Automatic rotation runs every 90 days. To force rotation now:

```bash
aws secretsmanager rotate-secret \
  --secret-id job-platform-prod/rds-credentials

# Watch progress
aws secretsmanager describe-secret \
  --secret-id job-platform-prod/rds-credentials \
  --query 'RotationEnabled,RotationRules,LastRotatedDate,VersionIdsToStages'
```

Spring Boot services pick up the new password automatically on the next Hikari pool cycle (≤10 minutes).

### Inspect CloudWatch logs

```bash
# Step Functions execution history
aws logs tail /aws/states/job-platform-JobOrchestrator --follow

# Per-service Lambda logs
aws logs tail /aws/lambda/job-platform-service2 --follow
aws logs tail /aws/lambda/job-platform-notifier --follow

# Query by executionId across all services
aws logs filter-log-events \
  --log-group-name /aws/lambda/job-platform-service3 \
  --filter-pattern "executionId=customer-sync-2024-11-27"
```

Logs are retained 30 days. Adjust in `modules/observability/main.tf` if needed.

### Recover from a failed execution

**If a service failed permanently**, inspect `job_status` to identify the failing point:

```bash
aws dynamodb query \
  --table-name job_status \
  --key-condition-expression "executionId = :e" \
  --expression-attribute-values '{":e":{"S":"<executionId>"}}' \
  --query 'Items[].[serviceId.S,status.S,errorMessage.S]' --output table
```

**Recovery options:**

| Situation | Action |
|---|---|
| Transient failure (API 500s) | Retry from Step Functions: `aws stepfunctions start-execution --state-machine-arn ... --input '{"executionId":"<same-id>","jobId":"...","services":[...]}'` — services are idempotent |
| Data corruption in staging | `DELETE FROM staging_table_2 WHERE execution_id = '...'` then re-run |
| Downstream (Service 3/4) failed | Re-invoke with `"services":["SERVICE_3","SERVICE_4"]` — upstream statuses still `SUCCESS` in `job_status` |
| Job definition wrong | Update `job_input` row, then re-trigger |
| `main_table` has stale row | `DELETE FROM main_table WHERE source_id = '...'` then re-run Service 4 only |

All four services are **idempotent** — safe to re-run against the same `executionId`:

- Service 1: `DELETE FROM staging_table_1 WHERE execution_id = ?` before insert
- Service 2: deterministic S3 key — retry overwrites
- Service 3: `DELETE FROM staging_table_2 WHERE execution_id = ?` before parse
- Service 4: `ON DUPLICATE KEY UPDATE` on `main_table.source_id`

---

## Promotion flow

```
[Dev apply]    →  manual verify  →  [Staging apply]  →  reviewer approval  →  [Prod apply]
```

**Module changes must promote through every environment.** Never apply a module change directly to prod.

**CI pipeline reference (GitHub Actions style):**

```yaml
# on: pull_request targeting main
- name: plan dev
  run: |
    cd infrastructure/environments/dev
    terraform init
    terraform plan -out=dev.tfplan

# on: merge to main
- name: apply dev
  run: terraform -chdir=infrastructure/environments/dev apply dev.tfplan

# on: manual tag dev-v*
- name: apply staging
  run: |
    cd infrastructure/environments/staging
    terraform init
    terraform plan -out=staging.tfplan
    terraform apply staging.tfplan

# on: manual approval
- name: apply prod
  run: |
    cd infrastructure/environments/prod
    terraform init
    terraform plan -out=prod.tfplan -input=false
    terraform apply prod.tfplan
```

**Verify provider parity across envs** before prod apply:

```bash
diff infrastructure/environments/dev/.terraform.lock.hcl \
     infrastructure/environments/prod/.terraform.lock.hcl
# Expect: identical, unless an intentional staged rollout
```

---

## Secrets management

| Environment | `db_password`, `service1_auth_key`, `service2_auth_key` |
|---|---|
| **dev (local)** | `secrets.auto.tfvars` (gitignored) |
| **staging (CI)** | `TF_VAR_*` env vars from CI secret store |
| **prod** | `TF_VAR_*` from CI vault (HashSM / SSM / 1Password CLI) |

**Never commit** `secrets.auto.tfvars`. Add to `.gitignore`:

```
infrastructure/environments/*/secrets.auto.tfvars
infrastructure/environments/*/terraform.tfstate*
infrastructure/environments/*/.terraform/
infrastructure/bootstrap/terraform.tfstate*
infrastructure/bootstrap/.terraform/
infrastructure/modules/db-bootstrap/files/pymysql/
```

**Post-deploy**: the Terraform-provided `db_password` is only used for the **initial** RDS creation. Rotation replaces it in Secrets Manager within 90 days. If your organization requires zero standing passwords, consider:
- Vault dynamic secrets
- Secrets Manager `random_password` generated by Terraform into a secret

### Accessing secrets

| Who | How |
|---|---|
| Services 1 & 2 | `SecretsProvider` (Caffeine cache, 10-min TTL) reads `job-platform-<env>/service1-api` / `service2-api` |
| Services 1–4 | `RdsDataSourceConfig` reads `job-platform-<env>/rds-credentials` on pool creation |
| Operators | `aws secretsmanager get-secret-value --secret-id job-platform-prod/rds-credentials` |

Rotation Lambda manages the RDS secret automatically — no manual intervention required.

---

## Database

**Schema** (applied by `modules/db-bootstrap` on first apply):

| Table | Purpose | Unique key |
|---|---|---|
| `staging_table_1` | Service 1 output | `(execution_id, source_id)` |
| `staging_table_2` | Service 3 output | — |
| `main_table` | Service 4 output | `source_id UNIQUE` |

See `modules/db-bootstrap/files/staging_tables.sql` for the full DDL.

**RDS Proxy** — all Java services connect to `<name-prefix>-proxy.proxy-xxxx.us-east-1.rds.amazonaws.com:3306`, not to the RDS instance directly. The proxy:
- Reads credentials from Secrets Manager on every new connection
- Enforces TLS
- Multiplexes (8 pool connections × N Lambdas → far fewer actual DB connections)

**Connection pool settings** (in `RdsDataSourceConfig`):
- `maxLifetime = 600_000` (10 min) — shorter than rotation interval, forces credential refresh
- `maximumPoolSize = 8` — small on purpose; RDS Proxy multiplexes
- `validationTimeout = 3_000` and `SELECT 1` test query

### Rotating DB password

Automated every 90 days. Manual rotation:

```bash
aws secretsmanager rotate-secret --secret-id job-platform-<env>/rds-credentials
```

Check completion:

```bash
aws secretsmanager describe-secret \
  --secret-id job-platform-<env>/rds-credentials \
  --query 'LastRotatedDate'
```

No service restart required.

---

## API reference

Base URL: `<terraform output api_base_url>` (e.g., `https://<api-id>.execute-api.us-east-1.amazonaws.com/prod`)

**All endpoints require SigV4 signing (`AWS_IAM` authorization).**

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/jobs/{jobId}/trigger` | Start a run |
| `GET`  | `/api/v1/jobs` | List job definitions |
| `GET`  | `/api/v1/jobs/{jobId}` | Get one definition |
| `GET`  | `/api/v1/jobs/executions/{executionId}` | Execution status (per-service) |

### `POST /api/v1/jobs/{jobId}/trigger`

**Body (all optional):**

```json
{
  "dateFrom":  "2024-11-01",
  "dateTo":    "2024-11-27",
  "pageSize":  500,
  "services":  ["SERVICE_1","SERVICE_2","SERVICE_3","SERVICE_4"],
  "dryRun":    false
}
```

Defaults:
- `dateFrom` / `dateTo` / `pageSize` → values from `job_input`
- `services` → all four
- `dryRun` → false

Dependency rules:
- `SERVICE_4` requires `SERVICE_3`
- `SERVICE_3` requires `SERVICE_2`

**Response 202 Accepted:**

```json
{
  "executionId": "customer-sync-2024-11-27-a1b2c3d4",
  "executionArn": "arn:aws:states:...",
  "jobId": "customer-sync",
  "startedAt": "2024-11-27T11:00:00Z",
  "status": "STARTED"
}
```

**Response 400** for unknown `jobId`, invalid `services`, or missing dependency.

### `GET /api/v1/jobs/executions/{executionId}`

```json
{
  "executionId": "customer-sync-2024-11-27-a1b2c3d4",
  "jobId": "customer-sync",
  "overallStatus": "SUCCESS",
  "startedAt": "2024-11-27T11:00:00Z",
  "completedAt": "2024-11-27T11:15:30Z",
  "services": [
    {"serviceId":"SERVICE_1","status":"SUCCESS","recordsProcessed":12500,"s3Url":null,"errorMessage":null,"startedAt":"...","completedAt":"..."},
    {"serviceId":"SERVICE_2","status":"SUCCESS","recordsProcessed":null,"s3Url":"s3://...","errorMessage":null,"startedAt":"...","completedAt":"..."},
    {"serviceId":"SERVICE_3","status":"SUCCESS","recordsProcessed":5000,"s3Url":"s3://...","errorMessage":null,"startedAt":"...","completedAt":"..."},
    {"serviceId":"SERVICE_4","status":"SUCCESS","recordsProcessed":5000,"s3Url":null,"errorMessage":null,"startedAt":"...","completedAt":"..."}
  ]
}
```

`overallStatus`:
- `SUCCESS` — all services `SUCCESS` or `SKIPPED`
- `FAILED` — any service `FAILED`
- `RUNNING` — any service `RUNNING` or `PENDING`

---

## Troubleshooting

### Lambda timeout on first invocation after deploy

**Symptom:** First Lambda invocation takes 20–40s and times out.
**Cause:** Spring Boot cold start (JVM boot + bean init + Secrets Manager fetch).
**Fix:**
- Pre-warm via `aws lambda invoke` after deploy (add to CI)
- Reduce init time: use `spring.main.lazy-initialization=true` in `application.properties` (accepted trade-off for warm start cost)
- Or add a scheduled Lambda warmer every 5 min (adds cost)

### `HikariPool - Start completed` never appears; Lambda times out at 30s

**Cause:** Lambda is in a private subnet without NAT or a VPC endpoint for the RDS proxy / Secrets Manager.
**Fix:**
- Verify `aws_vpc_endpoint.secretsmanager` exists and is associated with the Lambda's subnets
- Verify NAT gateway for outbound calls to external APIs (Services 1 & 2)
- Confirm security groups: Lambda SG → RDS Proxy SG on 3306

### `Secrets Manager throttling` errors

**Symptom:** `Rate exceeded` in service logs.
**Cause:** Cold-start storms across 36 concurrent jobs.
**Fix:**
- Increase `SecretsProvider` cache TTL (currently 10 min) if rotation tolerance allows
- Provisioned concurrency on Lambdas (expensive)
- Consider Lambda SnapStart for Java (April 2024 GA) — significantly reduces cold-start fetch frequency

### Rotation Lambda can't reach RDS

**Symptom:** `Task timed out after 60 seconds` in `/aws/lambda/<prefix>-rds-rotation`.
**Cause:** Rotation Lambda in wrong subnet or missing security group rule.
**Fix:**

```bash
# Verify rotation Lambda VPC config
aws lambda get-function-configuration \
  --function-name job-platform-<env>-rds-rotation \
  --query 'VpcConfig'

# Verify security group allows 3306 to RDS proxy
aws ec2 describe-security-groups \
  --group-ids <rotation_sg> \
  --query 'SecurityGroups[0].IpPermissionsEgress'
```

### Step Functions execution fails immediately with `AccessDeniedException`

**Cause:** SFN role missing `lambda:InvokeFunction` — usually because `modules/orchestration` wasn't applied after compute changes.
**Fix:** Re-apply the orchestration module. The invoke policy is attached there (not in `iam`) to avoid the circular dependency.

### `service3` skipped but `service2` shows `SUCCESS`

**Cause:** `job_status(executionId, SERVICE_2).s3Url` is empty.
**Fix:** Check Service 2 logs for the `upload` log line — if the S3 upload didn't complete, `markSuccess` would still fire with `null` s3Url. Look for `Uploaded N bytes to s3://...` in CloudWatch.

### `main_table` has duplicate `source_id`

**Cause:** Missing `UNIQUE` constraint on `main_table.source_id`.
**Fix:**

```sql
-- Connect to RDS (via bastion or SSM session) and run:
ALTER TABLE main_table ADD UNIQUE KEY uk_source_id (source_id);
```

Then re-run Service 4 for affected executions.

### API Gateway returns 403

**Cause:** Request not SigV4-signed, or IAM principal lacks `execute-api:Invoke`.
**Fix:** Use `awscurl` or `curl --aws-sigv4` as shown in the runbook. Ensure the IAM principal has:

```json
{
  "Effect": "Allow",
  "Action": "execute-api:Invoke",
  "Resource": "arn:aws:execute-api:us-east-1:<acct>:<api-id>/prod/*"
}
```

### Terraform: `Error acquiring the state lock`

**Cause:** A previous `terraform apply` crashed or was interrupted; S3 lockfile still present.
**Fix:**

```bash
aws s3 rm s3://<state-bucket>/job-platform/envs/<env>/terraform.tfstate.tflock
# Only do this when you are certain no apply is running
```

Then re-run.

---

## Cost notes

Approximate monthly cost for **prod** (us-east-1, at 36 daily jobs × ~30 executions/day):

| Resource | SKU | Cost/month |
|---|---|---|
| Lambda | 6 functions × 36 jobs/day, 1–2 GB, 30s avg | ~$15 |
| Step Functions | Standard, ~36 × 60 transitions/day | ~$2 |
| EventBridge Scheduler | 1 schedule | <$1 |
| DynamoDB | On-demand, ~10K writes/month | <$1 |
| RDS Proxy | db.r6g.xlarge backend | ~$15 (proxy) + $200 (instance) |
| RDS | Multi-AZ r6g.xlarge | ~$450 |
| S3 | 5K files/day × 1 MB × 365 days | ~$2 + requests |
| Secrets Manager | 3 secrets + rotation | ~$2 |
| NAT Gateway | 1 per env | ~$32 |
| API Gateway | HTTP API | <$1 |
| CloudWatch | Logs + alarms | ~$5 |
| **Total (prod)** | — | **~$525/month** |

Staging uses `db.t4g.medium` and single NAT — roughly $200/month.
Dev uses `db.t4g.small`, single NAT, and can be torn down when not in use.

**Cost controls:**

- Dev can be `terraform destroy`'d nightly (add a scheduled job if it's routinely unused)
- S3 lifecycle moves files to IA after 30 days and expires after 365 days
- CloudWatch log retention capped at 30 days

---

## Appendix

### A. Step Functions payload (Service → Lambda contract)

```json
{
  "executionId": "customer-sync-2024-11-27-a1b2c3d4",
  "jobId": "customer-sync",
  "dateFrom": "2024-11-26",
  "dateTo": "2024-11-27",
  "pageSize": 500,
  "services": ["SERVICE_1","SERVICE_2","SERVICE_3","SERVICE_4"]
}
```

### B. Service response (Lambda → Step Functions)

```json
{
  "executionId": "customer-sync-2024-11-27-a1b2c3d4",
  "jobId": "customer-sync",
  "serviceId": "SERVICE_2",
  "status": "SUCCESS",
  "recordsProcessed": null,
  "s3Url": "s3://bucket/year=2024/month=11/day=27/customer-sync-....csv",
  "message": null
}
```

Statuses: `SUCCESS`, `FAILED`, `SKIPPED`.

### C. DynamoDB schema

**`job_input`** (job definitions)

| Attribute | Key | Type | Example |
|---|---|---|---|
| `jobId` | PK | S | `customer-sync` |
| `serviceId` | SK | S | `SERVICE_1` |
| `dateFrom` | — | S | `2024-11-01` |
| `dateTo` | — | S | `2024-11-02` |
| `pageSize` | — | N | `500` |
| `updatedAt` | — | S | ISO-8601 |

**`job_status`** (execution state)

| Attribute | Key | Type | Example |
|---|---|---|---|
| `executionId` | PK | S | `customer-sync-2024-11-27-a1b2c3d4` |
| `serviceId` | SK | S | `SERVICE_1` |
| `jobId` | GSI hash | S | `customer-sync` |
| `status` | — | S | `SUCCESS` / `FAILED` / `SKIPPED` / `RUNNING` / `PENDING` |
| `recordsProcessed` | — | N | `12500` |
| `s3Url` | — | S | `s3://bucket/...` |
| `errorMessage` | — | S | error text |
| `startedAt` | GSI range | S | ISO-8601 |
| `completedAt` | — | S | ISO-8601 |

GSI: `jobId-startedAt-index` (for "list recent executions of a job").

### D. Secrets Manager layout

```
job-platform-<env>/service1-api
  { "endpoint": "https://api.example.com/v1/records", "auth_key": "..." }

job-platform-<env>/service2-api
  { "endpoint": "https://api.example.com/v1/csv", "auth_key": "..." }

job-platform-<env>/rds-credentials    ← rotated by Lambda every 90 days
  { "username": "...", "password": "...", "engine": "mysql",
    "host": "...", "port": 3306, "dbname": "staging_db" }
```

### E. IAM roles summary

| Role | Invoked by | Grants |
|---|---|---|
| `job-platform-<env>-service1` | Service 1 Lambda | DDB RW, Secrets read (S1 + RDS), VPC ENI |
| `job-platform-<env>-service2` | Service 2 Lambda | DDB RW, Secrets read (S2 + RDS), S3 Put, VPC ENI |
| `job-platform-<env>-service3` | Service 3 Lambda | DDB RW, Secrets read (RDS), S3 Get, VPC ENI |
| `job-platform-<env>-service4` | Service 4 Lambda | DDB RW, Secrets read (RDS), VPC ENI |
| `job-platform-<env>-notifier` | Notifier Lambda | DDB read (job_status only), SES Send |
| `job-platform-<env>-trigger-api` | Trigger Lambda | DDB RW, SFN StartExecution |
| `job-platform-<env>-sfn` | Step Functions | Lambda Invoke ×5, CloudWatch Logs |
| `job-platform-<env>-scheduler` | EventBridge Scheduler | SFN StartExecution |
| `job-platform-<env>-rds-proxy` | RDS Proxy | Secrets read (RDS) |

---

## Changelog

| Version | Change |
|---|---|
| 1.0.0 | Initial: 4 services + notifier + trigger-api, Step Functions, EventBridge Scheduler 11:00 UTC, S3 + KMS Terraform backend, RDS Proxy with 90-day rotation, multi-environment (dev/staging/prod) |