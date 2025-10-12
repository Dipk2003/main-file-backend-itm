# =============================================================================
# IndianTradeMart - Staging Environment Deployment Script (PowerShell)
# =============================================================================
# Deploy staging infrastructure and application with cost-optimized configurations

param(
    [Parameter(Mandatory=$false)]
    [switch]$Force = $false
)

# Configuration
$PROJECT_NAME = "indiantrademart"
$ENVIRONMENT = "staging"
$AWS_REGION = "ap-south-1"
$STACK_NAME = "$PROJECT_NAME-$ENVIRONMENT-infrastructure"

# Get script directory and project root
$SCRIPT_DIR = Split-Path -Parent $MyInvocation.MyCommand.Definition
$PROJECT_ROOT = Split-Path -Parent $SCRIPT_DIR

# Colors for output
$Colors = @{
    Red = "Red"
    Green = "Green"
    Yellow = "Yellow"
    Blue = "Cyan"
    Purple = "Magenta"
    Cyan = "DarkCyan"
}

# =============================================================================
# Utility Functions
# =============================================================================

function Write-Header {
    param([string]$Message)
    Write-Host "`n============================================" -ForegroundColor $Colors.Cyan
    Write-Host " $Message" -ForegroundColor $Colors.Cyan
    Write-Host "============================================`n" -ForegroundColor $Colors.Cyan
}

function Write-Step {
    param([string]$Message)
    Write-Host "➤ $Message" -ForegroundColor $Colors.Blue
}

function Write-Success {
    param([string]$Message)
    Write-Host "✓ $Message" -ForegroundColor $Colors.Green
}

function Write-Warning {
    param([string]$Message)
    Write-Host "⚠ $Message" -ForegroundColor $Colors.Yellow
}

function Write-Error {
    param([string]$Message)
    Write-Host "✗ $Message" -ForegroundColor $Colors.Red
    exit 1
}

function Confirm-Action {
    param([string]$Message)
    if ($Force) { return $true }
    
    $response = Read-Host "$Message (y/N)"
    return ($response -match "^[Yy]")
}

function Generate-Password {
    # Generate a random password
    $chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    $password = ""
    for ($i = 0; $i -lt 25; $i++) {
        $password += $chars[(Get-Random -Maximum $chars.Length)]
    }
    return $password
}

# =============================================================================
# Pre-deployment Checks
# =============================================================================

Write-Header "🔍 Pre-deployment Checks"

Write-Step "Checking required tools..."
$requiredTools = @("aws", "docker")
foreach ($tool in $requiredTools) {
    try {
        & $tool --version | Out-Null
        Write-Success "$tool is available"
    } catch {
        Write-Error "$tool is not available. Please install it first."
    }
}

Write-Step "Checking AWS credentials..."
try {
    $identity = aws sts get-caller-identity | ConvertFrom-Json
    Write-Success "AWS credentials configured for account: $($identity.Account)"
} catch {
    Write-Error "AWS credentials not configured. Please run 'aws configure' first."
}

Write-Step "Checking Docker daemon..."
try {
    docker info | Out-Null
    Write-Success "Docker daemon is running"
} catch {
    Write-Error "Docker daemon is not running. Please start Docker and try again."
}

Write-Success "All pre-deployment checks passed!"

# =============================================================================
# Configuration and Parameters
# =============================================================================

Write-Header "⚙️ Deployment Configuration"

Write-Host "Environment: $ENVIRONMENT" -ForegroundColor $Colors.Blue
Write-Host "AWS Region: $AWS_REGION" -ForegroundColor $Colors.Blue
Write-Host "Stack Name: $STACK_NAME" -ForegroundColor $Colors.Blue
Write-Host "Project: $PROJECT_NAME" -ForegroundColor $Colors.Blue

# Generate or get database password
$DB_PASSWORD_PARAM = "/indiantrademart/$ENVIRONMENT/database/master-password"
try {
    $existingPassword = aws ssm get-parameter --name $DB_PASSWORD_PARAM --region $AWS_REGION 2>$null
    if ($existingPassword) {
        Write-Step "Using existing database password from SSM..."
        $DB_PASSWORD = (aws ssm get-parameter --name $DB_PASSWORD_PARAM --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION)
    } else {
        throw "Parameter not found"
    }
} catch {
    Write-Step "Generating new database password..."
    $DB_PASSWORD = Generate-Password
    aws ssm put-parameter `
        --name $DB_PASSWORD_PARAM `
        --value $DB_PASSWORD `
        --type "SecureString" `
        --description "Master password for $ENVIRONMENT RDS database" `
        --region $AWS_REGION `
        --overwrite | Out-Null
    Write-Success "Database password stored in SSM Parameter Store"
}

# Staging-specific cost optimizations
Write-Host "`nStaging Environment Configurations:" -ForegroundColor $Colors.Purple
Write-Host "• Database: db.t3.micro (Single AZ)" -ForegroundColor $Colors.Blue
Write-Host "• ECS Task: 256 CPU / 512 MB Memory" -ForegroundColor $Colors.Blue
Write-Host "• Redis: Single node (cache.t3.micro)" -ForegroundColor $Colors.Blue
Write-Host "• Auto Scaling: 1-3 tasks" -ForegroundColor $Colors.Blue
Write-Host "• Fargate Spot enabled for cost savings" -ForegroundColor $Colors.Blue
Write-Host "• Log retention: 7 days" -ForegroundColor $Colors.Blue

if (-not (Confirm-Action "Proceed with staging deployment?")) {
    Write-Warning "Deployment cancelled."
    exit 0
}

# =============================================================================
# CloudFormation Deployment
# =============================================================================

Write-Header "🚀 Deploying Staging Infrastructure"

$CLOUDFORMATION_FILE = "$PROJECT_ROOT\cloudformation\staging-infrastructure.yml"

Write-Step "Validating CloudFormation template..."
try {
    aws cloudformation validate-template --template-body "file://$CLOUDFORMATION_FILE" --region $AWS_REGION | Out-Null
    Write-Success "CloudFormation template is valid"
} catch {
    Write-Error "CloudFormation template validation failed"
}

Write-Step "Checking if stack exists..."
try {
    $stackExists = aws cloudformation describe-stacks --stack-name $STACK_NAME --region $AWS_REGION 2>$null
    if ($stackExists) {
        Write-Warning "Stack $STACK_NAME already exists. This will update the existing stack."
        $STACK_OPERATION = "update-stack"
        if (-not (Confirm-Action "Continue with stack update?")) {
            Write-Warning "Deployment cancelled."
            exit 0
        }
    } else {
        throw "Stack not found"
    }
} catch {
    Write-Step "Creating new stack: $STACK_NAME"
    $STACK_OPERATION = "create-stack"
}

Write-Step "Deploying CloudFormation stack..."

try {
    aws cloudformation $STACK_OPERATION `
        --stack-name $STACK_NAME `
        --template-body "file://$CLOUDFORMATION_FILE" `
        --parameters `
            "ParameterKey=Environment,ParameterValue=$ENVIRONMENT" `
            "ParameterKey=ProjectName,ParameterValue=$PROJECT_NAME" `
            "ParameterKey=DBMasterPassword,ParameterValue=$DB_PASSWORD" `
            "ParameterKey=TaskCpu,ParameterValue=256" `
            "ParameterKey=TaskMemory,ParameterValue=512" `
            "ParameterKey=DesiredCapacity,ParameterValue=1" `
        --capabilities CAPABILITY_NAMED_IAM `
        --region $AWS_REGION | Out-Null

    Write-Success "CloudFormation deployment initiated"
} catch {
    Write-Error "Failed to initiate CloudFormation deployment: $($_.Exception.Message)"
}

Write-Step "Waiting for stack deployment to complete (this may take 10-15 minutes)..."
$waitCommand = if ($STACK_OPERATION -eq "create-stack") { "stack-create-complete" } else { "stack-update-complete" }

try {
    aws cloudformation wait $waitCommand --stack-name $STACK_NAME --region $AWS_REGION
    Write-Success "Infrastructure deployment completed successfully!"
} catch {
    Write-Error "Infrastructure deployment failed!"
}

# =============================================================================
# Post-deployment Setup
# =============================================================================

Write-Header "🔧 Post-deployment Configuration"

Write-Step "Retrieving stack outputs..."
$STACK_OUTPUTS = aws cloudformation describe-stacks --stack-name $STACK_NAME --query 'Stacks[0].Outputs' --region $AWS_REGION | ConvertFrom-Json

# Extract important values
$ALB_DNS = ($STACK_OUTPUTS | Where-Object { $_.OutputKey -eq "LoadBalancerDNS" }).OutputValue
$DB_ENDPOINT = ($STACK_OUTPUTS | Where-Object { $_.OutputKey -eq "DatabaseEndpoint" }).OutputValue
$REDIS_ENDPOINT = ($STACK_OUTPUTS | Where-Object { $_.OutputKey -eq "RedisEndpoint" }).OutputValue
$ECS_CLUSTER = ($STACK_OUTPUTS | Where-Object { $_.OutputKey -eq "ECSClusterName" }).OutputValue
$APP_URL = ($STACK_OUTPUTS | Where-Object { $_.OutputKey -eq "ApplicationURL" }).OutputValue

Write-Step "Setting up SSM parameters for application..."

# Database connection parameters
aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/database/url" `
    --value "jdbc:mysql://${DB_ENDPOINT}:3306/indiantrademart?useSSL=true&serverTimezone=Asia/Kolkata" `
    --type "SecureString" `
    --description "Database URL for $ENVIRONMENT environment" `
    --region $AWS_REGION `
    --overwrite | Out-Null

aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/database/username" `
    --value "admin" `
    --type "SecureString" `
    --description "Database username for $ENVIRONMENT environment" `
    --region $AWS_REGION `
    --overwrite | Out-Null

aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/database/password" `
    --value $DB_PASSWORD `
    --type "SecureString" `
    --description "Database password for $ENVIRONMENT environment" `
    --region $AWS_REGION `
    --overwrite | Out-Null

# Redis connection
aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/redis/host" `
    --value $REDIS_ENDPOINT `
    --type "String" `
    --description "Redis host for $ENVIRONMENT environment" `
    --region $AWS_REGION `
    --overwrite | Out-Null

# JWT Secret for staging
$JWT_SECRET = Generate-Password
aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/jwt/secret" `
    --value $JWT_SECRET `
    --type "SecureString" `
    --description "JWT secret for $ENVIRONMENT environment" `
    --region $AWS_REGION `
    --overwrite | Out-Null

# Razorpay test credentials (placeholder - update with real test keys)
aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/razorpay/key-id" `
    --value "rzp_test_staging_key_id" `
    --type "SecureString" `
    --description "Razorpay test key ID for $ENVIRONMENT" `
    --region $AWS_REGION `
    --overwrite | Out-Null

aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/razorpay/key-secret" `
    --value "rzp_test_staging_secret" `
    --type "SecureString" `
    --description "Razorpay test secret for $ENVIRONMENT" `
    --region $AWS_REGION `
    --overwrite | Out-Null

# Mail password for staging
aws ssm put-parameter `
    --name "/indiantrademart/$ENVIRONMENT/mail/password" `
    --value "staging_mail_password" `
    --type "SecureString" `
    --description "Mail server password for $ENVIRONMENT" `
    --region $AWS_REGION `
    --overwrite | Out-Null

Write-Success "SSM parameters configured"

# =============================================================================
# ECR Repository Setup
# =============================================================================

Write-Header "📦 Setting up ECR Repository"

$ECR_REPO_NAME = "itech-backend"
$AWS_ACCOUNT_ID = $identity.Account
$ECR_URI = "$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com/$ECR_REPO_NAME"

Write-Step "Checking ECR repository..."
try {
    aws ecr describe-repositories --repository-names $ECR_REPO_NAME --region $AWS_REGION | Out-Null
    Write-Success "ECR repository already exists"
} catch {
    Write-Step "Creating ECR repository..."
    aws ecr create-repository `
        --repository-name $ECR_REPO_NAME `
        --region $AWS_REGION `
        --image-tag-mutability MUTABLE `
        --image-scanning-configuration scanOnPush=true | Out-Null
    Write-Success "ECR repository created"
}

# Set lifecycle policy for staging (keep last 5 images)
Write-Step "Setting ECR lifecycle policy..."
$lifecyclePolicy = @'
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
'@

$lifecyclePolicy | Out-File -FilePath "$env:TEMP\ecr-lifecycle-policy.json" -Encoding UTF8

aws ecr put-lifecycle-policy `
    --repository-name $ECR_REPO_NAME `
    --lifecycle-policy-text "file://$env:TEMP\ecr-lifecycle-policy.json" `
    --region $AWS_REGION | Out-Null

Remove-Item "$env:TEMP\ecr-lifecycle-policy.json" -Force
Write-Success "ECR lifecycle policy set"

# =============================================================================
# Application Health Check
# =============================================================================

Write-Header "🏥 Application Health Verification"

Write-Step "Waiting for ECS service to stabilize..."
try {
    aws ecs wait services-stable `
        --cluster $ECS_CLUSTER `
        --services "$PROJECT_NAME-$ENVIRONMENT-service" `
        --region $AWS_REGION

    Write-Success "ECS service is stable"
} catch {
    Write-Warning "ECS service stabilization check failed, but continuing..."
}

Write-Step "Checking application health..."
$HEALTH_CHECK_COUNT = 0
$MAX_HEALTH_CHECKS = 10

while ($HEALTH_CHECK_COUNT -lt $MAX_HEALTH_CHECKS) {
    try {
        $response = Invoke-WebRequest -Uri "$APP_URL/actuator/health" -TimeoutSec 30
        if ($response.StatusCode -eq 200) {
            Write-Success "Application is healthy and responding!"
            break
        }
    } catch {
        $HEALTH_CHECK_COUNT++
        Write-Host "Health check attempt $HEALTH_CHECK_COUNT/$MAX_HEALTH_CHECKS... waiting 30s" -ForegroundColor $Colors.Yellow
        Start-Sleep 30
    }
}

if ($HEALTH_CHECK_COUNT -eq $MAX_HEALTH_CHECKS) {
    Write-Warning "Application health check failed after $MAX_HEALTH_CHECKS attempts"
    Write-Host "You may need to check the ECS service logs for issues." -ForegroundColor $Colors.Yellow
}

# =============================================================================
# Deployment Summary
# =============================================================================

Write-Header "📋 Staging Deployment Summary"

Write-Host @"

🎉 Staging Deployment Completed Successfully!

Environment Details:
• Environment: $ENVIRONMENT
• Region: $AWS_REGION
• Stack: $STACK_NAME

Application Access:
• Load Balancer URL: $APP_URL
• Health Check: $APP_URL/actuator/health
• API Docs: $APP_URL/swagger-ui.html

Infrastructure Details:
• ECS Cluster: $ECS_CLUSTER
• Database Endpoint: $DB_ENDPOINT
• Redis Endpoint: $REDIS_ENDPOINT

Cost Optimizations Applied:
• Database: db.t3.micro (Single AZ)
• ECS: 256 CPU / 512 MB Memory
• Redis: Single node cache.t3.micro
• Fargate Spot instances enabled
• Short log retention (7 days)

Next Steps:
1. Build and push your application: .\scripts\build-and-push.ps1 staging
2. Update Razorpay test credentials in SSM parameters
3. Set up monitoring and alerting for staging
4. Run integration tests against staging environment

Management Commands:
• View logs: .\scripts\environment-manager.ps1 -Environment staging -Action logs
• Scale service: .\scripts\environment-manager.ps1 -Environment staging -Action scale -ScaleCount 2
• Health check: .\scripts\environment-manager.ps1 -Environment staging -Action health

SSM Parameters Created:
• /indiantrademart/$ENVIRONMENT/database/*
• /indiantrademart/$ENVIRONMENT/redis/host
• /indiantrademart/$ENVIRONMENT/jwt/secret
• /indiantrademart/$ENVIRONMENT/razorpay/*
• /indiantrademart/$ENVIRONMENT/mail/password

Staging environment is ready for development and testing!

"@ -ForegroundColor $Colors.Green

Write-Success "Deployment script completed successfully!"