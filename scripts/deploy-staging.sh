#!/bin/bash

# =============================================================================
# IndianTradeMart - Staging Environment Deployment Script
# =============================================================================
# This script deploys the staging infrastructure and application with cost-optimized
# configurations for development and testing purposes.

set -e

# Color codes for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
PURPLE='\033[0;35m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

# Configuration
PROJECT_NAME="indiantrademart"
ENVIRONMENT="staging"
AWS_REGION="ap-south-1"
STACK_NAME="${PROJECT_NAME}-${ENVIRONMENT}-infrastructure"

# Directories
SCRIPT_DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" &> /dev/null && pwd )"
PROJECT_ROOT="$(dirname "$SCRIPT_DIR")"
CLOUDFORMATION_DIR="${PROJECT_ROOT}/cloudformation"

# =============================================================================
# Utility Functions
# =============================================================================

print_header() {
    echo -e "\n${CYAN}============================================${NC}"
    echo -e "${CYAN} $1${NC}"
    echo -e "${CYAN}============================================${NC}\n"
}

print_step() {
    echo -e "${BLUE}➤ $1${NC}"
}

print_success() {
    echo -e "${GREEN}✓ $1${NC}"
}

print_warning() {
    echo -e "${YELLOW}⚠ $1${NC}"
}

print_error() {
    echo -e "${RED}✗ $1${NC}"
    exit 1
}

# Check if command exists
check_command() {
    if ! command -v $1 &> /dev/null; then
        print_error "$1 could not be found. Please install $1 and try again."
    fi
}

# Prompt for user confirmation
confirm() {
    read -p "$(echo -e ${YELLOW}$1${NC}) " -n 1 -r
    echo
    if [[ ! $REPLY =~ ^[Yy]$ ]]; then
        echo "Deployment cancelled."
        exit 0
    fi
}

# Generate random password
generate_password() {
    openssl rand -base64 32 | tr -d "=+/" | cut -c1-25
}

# =============================================================================
# Pre-deployment Checks
# =============================================================================

print_header "🔍 Pre-deployment Checks"

print_step "Checking required tools..."
check_command aws
check_command jq
check_command docker

print_step "Checking AWS credentials..."
if ! aws sts get-caller-identity &>/dev/null; then
    print_error "AWS credentials not configured. Please run 'aws configure' first."
fi

print_step "Checking Docker daemon..."
if ! docker info &>/dev/null; then
    print_error "Docker daemon is not running. Please start Docker and try again."
fi

print_success "All pre-deployment checks passed!"

# =============================================================================
# Configuration and Parameters
# =============================================================================

print_header "⚙️ Deployment Configuration"

echo "Environment: ${ENVIRONMENT}"
echo "AWS Region: ${AWS_REGION}"
echo "Stack Name: ${STACK_NAME}"
echo "Project: ${PROJECT_NAME}"

# Generate or get database password
DB_PASSWORD_PARAM="/indiantrademart/${ENVIRONMENT}/database/master-password"
if aws ssm get-parameter --name "$DB_PASSWORD_PARAM" --region "$AWS_REGION" &>/dev/null; then
    print_step "Using existing database password from SSM..."
    DB_PASSWORD=$(aws ssm get-parameter --name "$DB_PASSWORD_PARAM" --with-decryption --query 'Parameter.Value' --output text --region "$AWS_REGION")
else
    print_step "Generating new database password..."
    DB_PASSWORD=$(generate_password)
    aws ssm put-parameter \
        --name "$DB_PASSWORD_PARAM" \
        --value "$DB_PASSWORD" \
        --type "SecureString" \
        --description "Master password for ${ENVIRONMENT} RDS database" \
        --region "$AWS_REGION" \
        --overwrite
    print_success "Database password stored in SSM Parameter Store"
fi

# Staging-specific cost optimizations
echo -e "\n${PURPLE}Staging Environment Configurations:${NC}"
echo "• Database: db.t3.micro (Single AZ)"
echo "• ECS Task: 256 CPU / 512 MB Memory"
echo "• Redis: Single node (cache.t3.micro)"
echo "• Auto Scaling: 1-3 tasks"
echo "• Fargate Spot enabled for cost savings"
echo "• Log retention: 7 days"

confirm "Proceed with staging deployment?"

# =============================================================================
# CloudFormation Deployment
# =============================================================================

print_header "🚀 Deploying Staging Infrastructure"

print_step "Validating CloudFormation template..."
aws cloudformation validate-template \
    --template-body file://${CLOUDFORMATION_DIR}/staging-infrastructure.yml \
    --region "$AWS_REGION" &>/dev/null

if [ $? -eq 0 ]; then
    print_success "CloudFormation template is valid"
else
    print_error "CloudFormation template validation failed"
fi

print_step "Checking if stack exists..."
if aws cloudformation describe-stacks --stack-name "$STACK_NAME" --region "$AWS_REGION" &>/dev/null; then
    print_warning "Stack $STACK_NAME already exists. This will update the existing stack."
    STACK_OPERATION="update-stack"
    confirm "Continue with stack update?"
else
    print_step "Creating new stack: $STACK_NAME"
    STACK_OPERATION="create-stack"
fi

print_step "Deploying CloudFormation stack..."

aws cloudformation ${STACK_OPERATION} \
    --stack-name "$STACK_NAME" \
    --template-body file://${CLOUDFORMATION_DIR}/staging-infrastructure.yml \
    --parameters \
        ParameterKey=Environment,ParameterValue=${ENVIRONMENT} \
        ParameterKey=ProjectName,ParameterValue=${PROJECT_NAME} \
        ParameterKey=DBMasterPassword,ParameterValue=${DB_PASSWORD} \
        ParameterKey=TaskCpu,ParameterValue=256 \
        ParameterKey=TaskMemory,ParameterValue=512 \
        ParameterKey=DesiredCapacity,ParameterValue=1 \
    --capabilities CAPABILITY_NAMED_IAM \
    --region "$AWS_REGION" &>/dev/null

if [ $? -eq 0 ]; then
    print_success "CloudFormation deployment initiated"
else
    print_error "Failed to initiate CloudFormation deployment"
fi

print_step "Waiting for stack deployment to complete (this may take 10-15 minutes)..."
aws cloudformation wait stack-${STACK_OPERATION%-stack}-complete \
    --stack-name "$STACK_NAME" \
    --region "$AWS_REGION"

if [ $? -eq 0 ]; then
    print_success "Infrastructure deployment completed successfully!"
else
    print_error "Infrastructure deployment failed!"
fi

# =============================================================================
# Post-deployment Setup
# =============================================================================

print_header "🔧 Post-deployment Configuration"

print_step "Retrieving stack outputs..."
STACK_OUTPUTS=$(aws cloudformation describe-stacks \
    --stack-name "$STACK_NAME" \
    --query 'Stacks[0].Outputs' \
    --region "$AWS_REGION")

# Extract important values
ALB_DNS=$(echo "$STACK_OUTPUTS" | jq -r '.[] | select(.OutputKey=="LoadBalancerDNS") | .OutputValue')
DB_ENDPOINT=$(echo "$STACK_OUTPUTS" | jq -r '.[] | select(.OutputKey=="DatabaseEndpoint") | .OutputValue')
REDIS_ENDPOINT=$(echo "$STACK_OUTPUTS" | jq -r '.[] | select(.OutputKey=="RedisEndpoint") | .OutputValue')
ECS_CLUSTER=$(echo "$STACK_OUTPUTS" | jq -r '.[] | select(.OutputKey=="ECSClusterName") | .OutputValue')
APP_URL=$(echo "$STACK_OUTPUTS" | jq -r '.[] | select(.OutputKey=="ApplicationURL") | .OutputValue')

print_step "Setting up SSM parameters for application..."

# Database connection parameters
aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/database/url" \
    --value "jdbc:mysql://${DB_ENDPOINT}:3306/indiantrademart?useSSL=true&serverTimezone=Asia/Kolkata" \
    --type "SecureString" \
    --description "Database URL for ${ENVIRONMENT} environment" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/database/username" \
    --value "admin" \
    --type "SecureString" \
    --description "Database username for ${ENVIRONMENT} environment" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/database/password" \
    --value "$DB_PASSWORD" \
    --type "SecureString" \
    --description "Database password for ${ENVIRONMENT} environment" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

# Redis connection
aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/redis/host" \
    --value "$REDIS_ENDPOINT" \
    --type "String" \
    --description "Redis host for ${ENVIRONMENT} environment" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

# JWT Secret for staging
JWT_SECRET=$(generate_password)
aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/jwt/secret" \
    --value "$JWT_SECRET" \
    --type "SecureString" \
    --description "JWT secret for ${ENVIRONMENT} environment" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

# Razorpay test credentials (these should be replaced with actual test keys)
aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/razorpay/key-id" \
    --value "rzp_test_staging_key_id" \
    --type "SecureString" \
    --description "Razorpay test key ID for ${ENVIRONMENT}" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/razorpay/key-secret" \
    --value "rzp_test_staging_secret" \
    --type "SecureString" \
    --description "Razorpay test secret for ${ENVIRONMENT}" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

# Mail password for staging
aws ssm put-parameter \
    --name "/indiantrademart/${ENVIRONMENT}/mail/password" \
    --value "staging_mail_password" \
    --type "SecureString" \
    --description "Mail server password for ${ENVIRONMENT}" \
    --region "$AWS_REGION" \
    --overwrite &>/dev/null

print_success "SSM parameters configured"

# =============================================================================
# ECR Repository Setup
# =============================================================================

print_header "📦 Setting up ECR Repository"

ECR_REPO_NAME="itech-backend"
ECR_URI="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/${ECR_REPO_NAME}"

print_step "Checking ECR repository..."
if ! aws ecr describe-repositories --repository-names "$ECR_REPO_NAME" --region "$AWS_REGION" &>/dev/null; then
    print_step "Creating ECR repository..."
    aws ecr create-repository \
        --repository-name "$ECR_REPO_NAME" \
        --region "$AWS_REGION" \
        --image-tag-mutability MUTABLE \
        --image-scanning-configuration scanOnPush=true &>/dev/null
    print_success "ECR repository created"
else
    print_success "ECR repository already exists"
fi

# Set lifecycle policy for staging (keep last 5 images)
print_step "Setting ECR lifecycle policy..."
cat > /tmp/ecr-lifecycle-policy.json << EOF
{
    "rules": [
        {
            "rulePriority": 1,
            "description": "Keep last 5 staging images",
            "selection": {
                "tagStatus": "tagged",
                "tagPrefixList": ["staging"],
                "countType": "imageCountMoreThan",
                "countNumber": 5
            },
            "action": {
                "type": "expire"
            }
        },
        {
            "rulePriority": 2,
            "description": "Keep last 10 untagged images",
            "selection": {
                "tagStatus": "untagged",
                "countType": "imageCountMoreThan",
                "countNumber": 10
            },
            "action": {
                "type": "expire"
            }
        }
    ]
}
EOF

aws ecr put-lifecycle-policy \
    --repository-name "$ECR_REPO_NAME" \
    --lifecycle-policy-text file:///tmp/ecr-lifecycle-policy.json \
    --region "$AWS_REGION" &>/dev/null

rm -f /tmp/ecr-lifecycle-policy.json
print_success "ECR lifecycle policy set"

# =============================================================================
# Application Health Check
# =============================================================================

print_header "🏥 Application Health Verification"

print_step "Waiting for ECS service to stabilize..."
aws ecs wait services-stable \
    --cluster "$ECS_CLUSTER" \
    --services "${PROJECT_NAME}-${ENVIRONMENT}-service" \
    --region "$AWS_REGION"

print_step "Checking application health..."
HEALTH_CHECK_COUNT=0
MAX_HEALTH_CHECKS=10

while [ $HEALTH_CHECK_COUNT -lt $MAX_HEALTH_CHECKS ]; do
    if curl -f -s "${APP_URL}/actuator/health" &>/dev/null; then
        print_success "Application is healthy and responding!"
        break
    else
        HEALTH_CHECK_COUNT=$((HEALTH_CHECK_COUNT + 1))
        echo "Health check attempt ${HEALTH_CHECK_COUNT}/${MAX_HEALTH_CHECKS}... waiting 30s"
        sleep 30
    fi
done

if [ $HEALTH_CHECK_COUNT -eq $MAX_HEALTH_CHECKS ]; then
    print_warning "Application health check failed after ${MAX_HEALTH_CHECKS} attempts"
    echo "You may need to check the ECS service logs for issues."
fi

# =============================================================================
# Deployment Summary
# =============================================================================

print_header "📋 Staging Deployment Summary"

cat << EOF

${GREEN}🎉 Staging Deployment Completed Successfully!${NC}

${CYAN}Environment Details:${NC}
• Environment: ${ENVIRONMENT}
• Region: ${AWS_REGION}
• Stack: ${STACK_NAME}

${CYAN}Application Access:${NC}
• Load Balancer URL: ${APP_URL}
• Health Check: ${APP_URL}/actuator/health
• API Docs: ${APP_URL}/swagger-ui.html

${CYAN}Infrastructure Details:${NC}
• ECS Cluster: ${ECS_CLUSTER}
• Database Endpoint: ${DB_ENDPOINT}
• Redis Endpoint: ${REDIS_ENDPOINT}

${CYAN}Cost Optimizations Applied:${NC}
• Database: db.t3.micro (Single AZ)
• ECS: 256 CPU / 512 MB Memory
• Redis: Single node cache.t3.micro
• Fargate Spot instances enabled
• Short log retention (7 days)

${YELLOW}Next Steps:${NC}
1. Update your domain DNS to point to: ${ALB_DNS}
2. Configure SSL certificate via AWS Certificate Manager
3. Update Razorpay test credentials in SSM parameters
4. Set up monitoring and alerting for staging
5. Run integration tests against staging environment

${YELLOW}Management Commands:${NC}
• View logs: aws logs tail "/ecs/${PROJECT_NAME}-${ENVIRONMENT}" --follow --region ${AWS_REGION}
• Scale service: aws ecs update-service --cluster ${ECS_CLUSTER} --service ${PROJECT_NAME}-${ENVIRONMENT}-service --desired-count <number> --region ${AWS_REGION}
• Deploy new image: Push to ECR with "staging-latest" tag

${CYAN}SSM Parameters Created:${NC}
• /indiantrademart/${ENVIRONMENT}/database/*
• /indiantrademart/${ENVIRONMENT}/redis/host
• /indiantrademart/${ENVIRONMENT}/jwt/secret
• /indiantrademart/${ENVIRONMENT}/razorpay/*
• /indiantrademart/${ENVIRONMENT}/mail/password

${GREEN}Staging environment is ready for development and testing!${NC}

EOF

print_success "Deployment script completed successfully!"