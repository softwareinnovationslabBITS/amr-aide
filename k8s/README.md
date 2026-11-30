# Optional Kubernetes deployment

Docker Compose on one server is the primary deployment. These manifests illustrate cluster deployment; cloud services are not required.

## Deployment

```bash
kubectl apply -k k8s/
kubectl delete -k k8s/
```

Configure Secrets, ConfigMaps and image tags before applying. Runtime settings must match the chosen deployment; values in local `.env` are not automatically copied into Kubernetes.

## Storage and scaling

[Storage manifests](03-storage.yaml) define local `hostPath` staging and separate retained PostgreSQL claims. Label the storage node `amr-aide.local-storage=true` so node affinity can place dependent pods correctly.

These volumes stay on that server disk. They do not replicate data or provide protection against host failure. Claim capacities are declarations to adjust for the actual disk/workload.

Ingestion replicas need the same staged files. Keep them on the staging node or supply real shared storage before spreading workers across nodes.

Studio publishes persistent canonical batches through RabbitMQ and waits for analytical commit receipts. HTTP handles dataset controls and refresh. Replica counts and rollout settings illustrate scaling; they are not proof of zero downtime.

## Backup

The scripts under [scripts](scripts) export PostgreSQL archives and restore them into disposable databases for verification:

```bash
BACKUP_DIR=/secure/backup/path bash k8s/scripts/backup-postgres.sh
NAMESPACE=amr-aide bash k8s/scripts/verify-postgres-backup.sh ingestion-db ARCHIVE_PATH
```

Use `{BACKUP_DIR:required}` and `{NAMESPACE:amr-aide}` for the selected deployment. Keep archives private and verify restoration while writes are idle.


See [main deployment](../README.md), [architecture](../docs/architecture.md), [storage](../docs/analytical-workspaces.md) and [testing](../docs/testing.md).
