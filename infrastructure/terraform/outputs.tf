# Terraform Outputs for Indian Trade Mart Platform

# Networking Outputs
output "vpc_id" {
  description = "ID of the VPC"
  value       = module.vpc.vpc_id
}

output "vpc_cidr_block" {
  description = "CIDR block of the VPC"
  value       = module.vpc.vpc_cidr_block
}

output "private_subnets" {
  description = "List of IDs of private subnets"
  value       = module.vpc.private_subnets
}

output "public_subnets" {
  description = "List of IDs of public subnets"
  value       = module.vpc.public_subnets
}

output "database_subnets" {
  description = "List of IDs of database subnets"
  value       = module.vpc.database_subnets
}

# Load Balancer Outputs
output "alb_dns_name" {
  description = "DNS name of the load balancer"
  value       = aws_lb.main.dns_name
}

output "alb_zone_id" {
  description = "Zone ID of the load balancer"
  value       = aws_lb.main.zone_id
}

output "alb_arn" {
  description = "ARN of the load balancer"
  value       = aws_lb.main.arn
}

# SSL Certificate Outputs
output "acm_certificate_arn" {
  description = "ARN of the SSL certificate"
  value       = aws_acm_certificate.main.arn
}

output "acm_certificate_status" {
  description = "Status of the SSL certificate"
  value       = aws_acm_certificate.main.status
}

# ECS Cluster Outputs
output "ecs_cluster_id" {
  description = "ID of the ECS cluster"
  value       = aws_ecs_cluster.main.id
}

output "ecs_cluster_name" {
  description = "Name of the ECS cluster"
  value       = aws_ecs_cluster.main.name
}

output "ecs_cluster_arn" {
  description = "ARN of the ECS cluster"
  value       = aws_ecs_cluster.main.arn
}

# ECR Repository Outputs
output "ecr_app_repository_url" {
  description = "URL of the app ECR repository"
  value       = aws_ecr_repository.app.repository_url
}

output "ecr_worker_repository_url" {
  description = "URL of the worker ECR repository"
  value       = aws_ecr_repository.worker.repository_url
}

output "ecr_scheduler_repository_url" {
  description = "URL of the scheduler ECR repository"
  value       = aws_ecr_repository.scheduler.repository_url
}

# Database Outputs
output "rds_endpoint" {
  description = "RDS instance endpoint"
  value       = aws_db_instance.main.endpoint
  sensitive   = true
}

output "rds_port" {
  description = "RDS instance port"
  value       = aws_db_instance.main.port
}

output "rds_database_name" {
  description = "RDS database name"
  value       = aws_db_instance.main.db_name
}

output "rds_username" {
  description = "RDS instance username"
  value       = aws_db_instance.main.username
  sensitive   = true
}

output "rds_read_replica_endpoint" {
  description = "RDS read replica endpoint"
  value       = var.environment == "production" ? aws_db_instance.read_replica[0].endpoint : null
  sensitive   = true
}

# Redis Outputs
output "redis_primary_endpoint" {
  description = "Redis primary endpoint"
  value       = aws_elasticache_replication_group.main.primary_endpoint_address
  sensitive   = true
}

output "redis_port" {
  description = "Redis port"
  value       = aws_elasticache_replication_group.main.port
}

# S3 Bucket Outputs
output "s3_app_assets_bucket" {
  description = "Name of the app assets S3 bucket"
  value       = aws_s3_bucket.app_assets.bucket
}

output "s3_user_uploads_bucket" {
  description = "Name of the user uploads S3 bucket"
  value       = aws_s3_bucket.user_uploads.bucket
}

output "s3_backups_bucket" {
  description = "Name of the backups S3 bucket"
  value       = aws_s3_bucket.backups.bucket
}

output "s3_alb_logs_bucket" {
  description = "Name of the ALB logs S3 bucket"
  value       = aws_s3_bucket.alb_logs.bucket
}

# Secrets Manager Outputs
output "db_secret_arn" {
  description = "ARN of the database credentials secret"
  value       = aws_secretsmanager_secret.db_credentials.arn
  sensitive   = true
}

output "redis_secret_arn" {
  description = "ARN of the Redis credentials secret"
  value       = aws_secretsmanager_secret.redis_credentials.arn
  sensitive   = true
}

# Security Group Outputs
output "alb_security_group_id" {
  description = "ID of the ALB security group"
  value       = aws_security_group.alb.id
}

output "app_security_group_id" {
  description = "ID of the application security group"
  value       = aws_security_group.app.id
}

output "rds_security_group_id" {
  description = "ID of the RDS security group"
  value       = aws_security_group.rds.id
}

output "redis_security_group_id" {
  description = "ID of the Redis security group"
  value       = aws_security_group.redis.id
}

# IAM Role Outputs
output "ecs_task_execution_role_arn" {
  description = "ARN of the ECS task execution role"
  value       = aws_iam_role.ecs_task_execution.arn
}

output "ecs_task_role_arn" {
  description = "ARN of the ECS task role"
  value       = aws_iam_role.ecs_task.arn
}

# CloudWatch Outputs
output "cloudwatch_log_group_app" {
  description = "Name of the app CloudWatch log group"
  value       = aws_cloudwatch_log_group.app_logs.name
}

output "cloudwatch_log_group_worker" {
  description = "Name of the worker CloudWatch log group"
  value       = aws_cloudwatch_log_group.worker_logs.name
}

output "cloudwatch_log_group_scheduler" {
  description = "Name of the scheduler CloudWatch log group"
  value       = aws_cloudwatch_log_group.scheduler_logs.name
}

# SNS Topic Output
output "sns_alerts_topic_arn" {
  description = "ARN of the SNS alerts topic"
  value       = aws_sns_topic.alerts.arn
}

# WAF Output
output "waf_web_acl_arn" {
  description = "ARN of the WAF web ACL"
  value       = aws_wafv2_web_acl.main.arn
}

# Route 53 Outputs (if domain is configured)
output "route53_zone_id" {
  description = "Route 53 hosted zone ID"
  value       = var.domain_name != "" ? data.aws_route53_zone.main[0].zone_id : null
}

output "route53_name_servers" {
  description = "Route 53 name servers"
  value       = var.domain_name != "" ? data.aws_route53_zone.main[0].name_servers : null
}

# Application URLs
output "application_url" {
  description = "URL of the application"
  value       = var.domain_name != "" ? "https://${var.domain_name}" : "https://${aws_lb.main.dns_name}"
}

output "application_health_check_url" {
  description = "Health check URL of the application"
  value       = var.domain_name != "" ? "https://${var.domain_name}/health" : "https://${aws_lb.main.dns_name}/health"
}

# Environment Information
output "environment" {
  description = "Environment name"
  value       = var.environment
}

output "project_name" {
  description = "Project name"
  value       = var.project_name
}

output "aws_region" {
  description = "AWS region"
  value       = var.aws_region
}

# Auto Scaling Group Outputs
output "ecs_autoscaling_target_arn" {
  description = "ARN of the ECS auto scaling target"
  value       = aws_appautoscaling_target.app.arn
}

# CloudWatch Dashboard Output
output "cloudwatch_dashboard_url" {
  description = "URL of the CloudWatch dashboard"
  value       = "https://${var.aws_region}.console.aws.amazon.com/cloudwatch/home?region=${var.aws_region}#dashboards:name=${aws_cloudwatch_dashboard.main.dashboard_name}"
}

# Cost Optimization Outputs
output "spot_fleet_request_id" {
  description = "ID of the spot fleet request (if enabled)"
  value       = var.use_spot_instances ? aws_spot_fleet_request.main[0].id : null
}

# Backup Information
output "db_backup_retention_period" {
  description = "Database backup retention period"
  value       = var.db_backup_retention_period
}

# Security Information
output "kms_key_id" {
  description = "ID of the KMS key for database encryption"
  value       = aws_kms_key.db.id
  sensitive   = true
}

# Network Security
output "nat_gateway_ids" {
  description = "List of IDs of the NAT gateways"
  value       = module.vpc.natgw_ids
}

output "internet_gateway_id" {
  description = "ID of the Internet Gateway"
  value       = module.vpc.igw_id
}

# Compliance and Audit
output "config_bucket_name" {
  description = "Name of the AWS Config bucket"
  value       = var.enable_config ? aws_s3_bucket.config_bucket[0].bucket : null
}

output "cloudtrail_bucket_name" {
  description = "Name of the CloudTrail bucket"
  value       = var.enable_cloudtrail ? aws_s3_bucket.cloudtrail[0].bucket : null
}

# Resource Tags
output "common_tags" {
  description = "Common tags applied to resources"
  value       = local.common_tags
}

# Service Discovery
output "service_discovery_namespace_id" {
  description = "ID of the service discovery namespace"
  value       = var.enable_service_discovery ? aws_service_discovery_private_dns_namespace.main[0].id : null
}

# Container Insights
output "container_insights_status" {
  description = "Status of container insights"
  value       = var.enable_container_insights ? "enabled" : "disabled"
}