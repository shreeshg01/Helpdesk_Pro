# HelpDesk Pro: AWS deployment design

## Target architecture

```
          Users (browser)
                │ HTTPS
        ┌───────▼────────┐
        │ Route 53 + ACM │  DNS and TLS certificate
        └───────┬────────┘
        ┌───────▼────────┐
        │  Application   │  public subnets; health check → /actuator/health/readiness
        │ Load Balancer  │
        └───────┬────────┘
        ┌───────▼────────┐
        │  ECS Fargate   │  private subnets, 2+ tasks across 2 AZs
        │ helpdesk-pro   │  image from ECR, env vars + secrets injected
        └──┬──────────┬──┘
           │          │
  ┌────────▼───┐  ┌───▼──────────────┐
  │    RDS     │  │ Secrets Manager  │  DB_PASSWORD, JWT_SECRET
  │ PostgreSQL │  └──────────────────┘
  │ (Multi-AZ) │
  └────────────┘   CloudWatch Logs + metrics + alarms
```

## Why these choices

| Need | Choice | Reason |
|---|---|---|
| Run the container | **ECS Fargate** | No servers to patch. Scales by task count. Simpler than EKS for one service. |
| Database | **RDS PostgreSQL** (Multi-AZ in prod) | Same engine as local. Automated backups and failover. |
| Secrets | **Secrets Manager** | `JWT_SECRET` and `DB_PASSWORD` never live in the image or in git. ECS injects them as env vars. |
| Config | Task-definition env vars | 12-factor: the same image runs in dev, staging and prod. |
| Traffic + TLS | **ALB + ACM** | Free certificates. Health checks use Actuator probes. |
| Logs / metrics | **CloudWatch** (awslogs driver) | Each log line carries the `X-Request-Id`. Alarms on 5xx rate and unhealthy hosts. |
| Images | **ECR** | Private registry next to ECS. Image scanning on push. |

## Network and security

- VPC with public subnets (ALB only) and private subnets (ECS tasks, RDS).
- Security groups: ALB accepts 443 from anywhere → tasks accept 8080 from the ALB only → RDS accepts 5432 from tasks only.
- Tasks run as a non-root user (see Dockerfile). The IAM task role can read only its own secrets.
- `/actuator/**` other than health and info requires an ADMIN token. The ALB can also block `/actuator/metrics` from the internet.

## Release pipeline

1. Push to `main` → GitHub Actions runs `mvn verify` (the existing CI).
2. On success: build the Docker image, tag it with the git SHA and push it to ECR (via OIDC, so no AWS keys are stored in GitHub).
3. Register a new task definition revision and update the ECS service. A rolling deploy keeps old tasks until the new ones pass health checks.
4. Flyway migrates the schema on startup. Migrations are additive (expand, then contract) so old and new versions can run side by side during the rollout.
5. Rollback = redeploy the previous task definition revision.

## Scaling and the scheduled job

- Target-tracking auto scaling on CPU (for example 60%), from 2 to 6 tasks.
- The auto-close job runs inside every task. That's safe because closing an already-closed ticket is impossible (the state machine rejects it) and `@Version` optimistic locking prevents double updates. At larger scale, add ShedLock or move the job to an EventBridge Scheduler task.

## Rough monthly cost (small production, us-east-1)

2 Fargate tasks (0.5 vCPU / 1 GB) ≈ $30 · RDS db.t4g.micro Multi-AZ ≈ $30 · ALB ≈ $20 · plus small amounts for CloudWatch, Secrets Manager and ECR. Total ≈ **$85/month**. A single-AZ dev environment costs about half that.
