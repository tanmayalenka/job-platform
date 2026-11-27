# Job Platform

Serverless data ingestion and job orchestration platform.

## Modules
| Module | Purpose |
|---|---|
| `common` | DynamoDB entities, repositories, Secrets Manager provider, RDS DataSource |
| `service1` | Paginated external API → RDS staging (`staging_table_1`) |
| `service2` | CSV external API → S3 (`year=/month=/day=`) |
| `service3` | S3 CSV → RDS staging (`staging_table_2`) — runs only if Service 2 succeeded |
| `service4` | RDS staging → main table (clears staging) |
| `notifier` | SES notifications for job success/failure |
| `trigger-api` | API Gateway-backed manual trigger + status endpoints |

## Key schema decisions
- **`jobId`** = job *definition* (e.g., `customer-sync`). Stored in `job_input`.
- **`executionId`** = a single *run* (e.g., `customer-sync-2024-11-27-a1b2c3d4`). Stored in `job_status`.
- `job_status` PK = `executionId`, SK = `serviceId` (SERVICE_1..SERVICE_4).
- `job_input` PK = `jobId`, SK = `serviceId`.

## Build
    mvn clean install

## Services 1–4 Lambda payload (Step Functions → Lambda)
    {
      "executionId": "customer-sync-2024-11-27-a1b2c3d4",
      "jobId": "customer-sync",
      "dateFrom": "2024-11-26",
      "dateTo": "2024-11-27",
      "pageSize": 500,
      "services": ["SERVICE_1","SERVICE_2","SERVICE_3","SERVICE_4"]
    }

## Trigger API
- `POST /api/v1/jobs/{jobId}/trigger`
- `GET  /api/v1/jobs`
- `GET  /api/v1/jobs/{jobId}`
- `GET  /api/v1/jobs/executions/{executionId}`