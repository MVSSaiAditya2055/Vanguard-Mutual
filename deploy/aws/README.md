# Deploying Vanguard Mutual to AWS (EC2 + Docker Compose)

```
GitHub push ─► GitHub Actions ─► builds 7 images ─► Amazon ECR
                     │
                     └─► SSM Run Command ─► EC2 (t3.large) ─► docker compose pull && up
                                              ├─ frontend (Nginx :80, public)
                                              ├─ api-gateway, eureka, auth/policy/claim/settlement
                                              └─ postgres (data on encrypted EBS)
```

| File | Purpose |
|------|---------|
| [`cloudformation.yml`](cloudformation.yml) | VPC, security group (80/443 only), EC2 + Elastic IP, 7 ECR repos, S3 deploy bucket, GitHub OIDC deploy role |
| [`docker-compose.aws.yml`](docker-compose.aws.yml) | Production compose: pulls images from ECR, only port 80 exposed, memory limits, log rotation, no default secrets |
| [`deploy.sh`](deploy.sh) | Runs on the server: ECR login, `docker compose pull`, `up -d` |
| [`../../.github/workflows/deploy-aws.yml`](../../.github/workflows/deploy-aws.yml) | CI/CD: build & push on every push to `main`, then deploy |

Secrets (DB password and JWT secret) are **randomly generated on the server** the first time it boots (`/opt/vanguard/.env`). They never go into git or GitHub. No SSH keys are needed: you get a shell through SSM Session Manager.

**Rough cost:** t3.large is about \$60/mo on-demand (t3.medium is about \$30/mo), plus 30 GB gp3 (about \$2.40), plus the public IPv4 address (about \$3.60). ECR, S3 and SSM cost cents.

---

## 1. One-time prerequisites

1. An AWS account and an IAM user/role with admin rights (or rights to create CloudFormation, EC2, IAM, ECR, S3).
2. Configure the AWS CLI (already installed on this machine):
   ```powershell
   aws configure            # access key, secret, region e.g. ap-south-1
   aws sts get-caller-identity
   ```
3. Check whether your account already has a GitHub OIDC provider:
   ```powershell
   aws iam list-open-id-connect-providers
   ```
   If the output contains `token.actions.githubusercontent.com`, use `CreateGitHubOIDCProvider=false` in step 2.

## 2. Create the infrastructure

Run from the repository root (pick your region):

```powershell
aws cloudformation deploy `
  --stack-name vanguard `
  --template-file deploy/aws/cloudformation.yml `
  --capabilities CAPABILITY_NAMED_IAM `
  --region ap-south-1 `
  --parameter-overrides InstanceType=t3.large CreateGitHubOIDCProvider=true GitHubRepo=MVSSaiAditya2055/Vanguard-Mutual GitHubBranch=main
```

This takes about 3–5 minutes. Then print the outputs:

```powershell
aws cloudformation describe-stacks --stack-name vanguard --region ap-south-1 `
  --query "Stacks[0].Outputs" --output table
```

## 3. Configure GitHub repository variables

In GitHub, go to **Settings → Secrets and variables → Actions → Variables tab → New repository variable** and add:

| Variable | Value |
|----------|-------|
| `AWS_REGION` | e.g. `ap-south-1` |
| `AWS_DEPLOY_ROLE_ARN` | output `GitHubDeployRoleArn` |
| `DEPLOY_BUCKET` | output `DeployBucketName` |
| `EC2_INSTANCE_ID` | output `InstanceId` |

(These are *variables*, not secrets. Nothing sensitive is stored in GitHub; auth uses short-lived OIDC credentials.)

Or, with the GitHub CLI:
```powershell
gh variable set AWS_REGION --body ap-south-1
gh variable set AWS_DEPLOY_ROLE_ARN --body <GitHubDeployRoleArn>
gh variable set DEPLOY_BUCKET --body <DeployBucketName>
gh variable set EC2_INSTANCE_ID --body <InstanceId>
```

## 4. Deploy

Commit and push these new files to `main`:

```powershell
git add .gitattributes deploy/aws .github/workflows/deploy-aws.yml
git commit -m "Add AWS deployment (EC2 + ECR + GitHub Actions)"
git push origin main
```

Watch **Actions → Deploy to AWS**. The first run takes about 8–12 minutes (Maven downloads). Later runs are faster because of build caching. You can also re-run it any time from **Actions → Deploy to AWS → Run workflow**.

When it's green, open the `AppUrl` output (`http://<elastic-ip>`). The Spring services need about 1–2 minutes after start to register with Eureka. Until then, API calls may return 503.

---

## Operating the server

Open a shell on the instance (needs the [Session Manager plugin](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-working-with-install-plugin.html)), or use **EC2 console → Connect → Session Manager**:

```powershell
aws ssm start-session --target <InstanceId> --region ap-south-1
```

```bash
sudo -i
cd /opt/vanguard
docker compose ps
docker compose logs -f --tail=200 api-gateway      # or auth-service, postgres, ...
docker stats --no-stream                            # memory usage
cat .env                                            # generated DB password / JWT secret
```

**Roll back** to an earlier commit's images: `/opt/vanguard/deploy.sh <old-git-sha>` (ECR keeps the last 10 images per service).

**Database backup:**
```bash
docker exec vanguard-postgres pg_dump -U vanguard vanguard-mutual | gzip > /root/backup-$(date +%F).sql.gz
```
You can also enable EBS snapshots with AWS Backup or Data Lifecycle Manager.

## Troubleshooting

| Symptom | Fix |
|---------|-----|
| `Not authorized to perform sts:AssumeRoleWithWebIdentity` | `GitHubRepo` / `GitHubBranch` stack parameters must exactly match the repo and branch (case-sensitive). |
| Stack fails on `GitHubOIDCProvider` "already exists" | Redeploy with `CreateGitHubOIDCProvider=false`. |
| SSM step stuck at `Pending` / `InvalidInstanceId` | The instance is still booting or the SSM agent isn't registered yet. Wait 2–3 minutes after stack creation and re-run. |
| Containers restarting / `OOMKilled` | Use `t3.large` or bigger, or raise `mem_limit` in `docker-compose.aws.yml`. |
| Site loads but login fails with 503 | Services are still registering with Eureka. Wait 1–2 minutes and check `docker compose logs api-gateway`. |

## Next steps (optional)

- **Custom domain + HTTPS:** point an A record at the Elastic IP, then put a Caddy/Certbot container in front, or put an ALB + ACM certificate in front of the instance.
- **Managed database:** move Postgres to RDS by changing `SPRING_DATASOURCE_URL` in the compose file.

## Tear down

```powershell
# The S3 bucket must be empty before the stack can delete it (ECR repos are emptied automatically)
aws s3 rm s3://<DeployBucketName> --recursive
aws cloudformation delete-stack --stack-name vanguard --region ap-south-1
```
> ⚠️ This deletes the EC2 instance **and the Postgres data** on it. Back up first.
