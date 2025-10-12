#!/bin/bash

# =============================================================================
# AWS Infrastructure Deployment Script for IndianTradeMart
# =============================================================================

set -e

# Configuration
STACK_NAME="itech-infrastructure"
REGION=${AWS_REGION:-"ap-south-1"}
ENVIRONMENT=${ENVIRONMENT:-"prod"}
PROFILE=${AWS_PROFILE:-"default"}

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Function to print colored messages
print_message() {
    echo -e "${BLUE}[INFO]${NC} $1"
}

print_success() {
    echo -e "${GREEN}[SUCCESS]${NC} $1"
}

print_warning() {
    echo -e "${YELLOW}[WARNING]${NC} $1"
}

print_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Function to check if AWS CLI is installed
check_aws_cli() {
    if ! command -v aws &> /dev/null; then
        print_error "AWS CLI is not installed. Please install it first."
        exit 1
    fi
    
    print_success "AWS CLI is installed"
    
    # Check if credentials are configured
    if ! aws sts get-caller-identity --profile $PROFILE &> /dev/null; then
        print_error "AWS credentials are not configured for profile: $PROFILE"
        exit 1
    fi
    
    print_success "AWS credentials are configured"
}

# Function to validate CloudFormation template
validate_template() {
    print_message "Validating CloudFormation template..."
    
    if aws cloudformation validate-template \
        --template-body file://cloudformation-infrastructure.yaml \
        --profile $PROFILE \
        --region $REGION > /dev/null; then
        print_success "CloudFormation template is valid"
    else
        print_error "CloudFormation template validation failed"
        exit 1
    fi
}

# Function to check if stack exists
stack_exists() {
    aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION > /dev/null 2>&1
}

# Function to wait for stack operation to complete
wait_for_stack() {
    local operation=$1
    print_message "Waiting for stack $operation to complete..."
    
    aws cloudformation wait stack-${operation}-complete \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION
    
    if [ $? -eq 0 ]; then
        print_success "Stack $operation completed successfully"
    else
        print_error "Stack $operation failed"
        exit 1
    fi
}

# Function to create or update stack
deploy_stack() {
    local action
    
    if stack_exists; then
        action="update"
        print_message "Stack exists. Updating stack..."
        
        aws cloudformation update-stack \
            --stack-name $STACK_NAME \
            --template-body file://cloudformation-infrastructure.yaml \
            --parameters ParameterKey=Environment,ParameterValue=$ENVIRONMENT \
            --capabilities CAPABILITY_NAMED_IAM \
            --profile $PROFILE \
            --region $REGION \
            --tags Key=Environment,Value=$ENVIRONMENT \
                   Key=Project,Value=IndianTradeMart \
                   Key=ManagedBy,Value=CloudFormation \
                   Key=DeployedBy,Value=$USER \
                   Key=DeployedAt,Value=$(date -u +"%Y-%m-%dT%H:%M:%SZ")
        
        wait_for_stack "update"
    else
        action="create"
        print_message "Stack does not exist. Creating new stack..."
        
        aws cloudformation create-stack \
            --stack-name $STACK_NAME \
            --template-body file://cloudformation-infrastructure.yaml \
            --parameters ParameterKey=Environment,ParameterValue=$ENVIRONMENT \
            --capabilities CAPABILITY_NAMED_IAM \
            --profile $PROFILE \
            --region $REGION \
            --enable-termination-protection \
            --tags Key=Environment,Value=$ENVIRONMENT \
                   Key=Project,Value=IndianTradeMart \
                   Key=ManagedBy,Value=CloudFormation \
                   Key=DeployedBy,Value=$USER \
                   Key=DeployedAt,Value=$(date -u +"%Y-%m-%dT%H:%M:%SZ")
        
        wait_for_stack "create"
    fi
}

# Function to get stack outputs
get_stack_outputs() {
    print_message "Retrieving stack outputs..."
    
    aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'Stacks[0].Outputs' \
        --output table
}

# Function to setup Systems Manager parameters
setup_ssm_parameters() {
    print_message "Setting up Systems Manager parameters..."
    
    # Get database credentials from Secrets Manager
    DB_SECRET_ARN=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'Stacks[0].Outputs[?OutputKey==`DatabaseSecretArn`].OutputValue' \
        --output text)
    
    if [ -n "$DB_SECRET_ARN" ]; then
        print_message "Database secret ARN found: $DB_SECRET_ARN"
    fi
    
    # Set up application parameters
    aws ssm put-parameter \
        --name "/itech/prod/database/driver" \
        --value "com.mysql.cj.jdbc.Driver" \
        --type "String" \
        --profile $PROFILE \
        --region $REGION \
        --overwrite || true
    
    aws ssm put-parameter \
        --name "/itech/prod/redis/port" \
        --value "6379" \
        --type "String" \
        --profile $PROFILE \
        --region $REGION \
        --overwrite || true
    
    aws ssm put-parameter \
        --name "/itech/prod/redis/database" \
        --value "2" \
        --type "String" \
        --profile $PROFILE \
        --region $REGION \
        --overwrite || true
    
    # Generate JWT secret if not exists
    if ! aws ssm get-parameter \
        --name "/itech/prod/jwt/secret" \
        --profile $PROFILE \
        --region $REGION > /dev/null 2>&1; then
        
        JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')
        aws ssm put-parameter \
            --name "/itech/prod/jwt/secret" \
            --value "$JWT_SECRET" \
            --type "SecureString" \
            --profile $PROFILE \
            --region $REGION
        
        print_success "JWT secret generated and stored in SSM"
    fi
    
    print_success "Systems Manager parameters configured"
}

# Function to create ECR repository
create_ecr_repository() {
    local repo_name="itech-backend"
    
    print_message "Creating ECR repository..."
    
    if ! aws ecr describe-repositories \
        --repository-names $repo_name \
        --profile $PROFILE \
        --region $REGION > /dev/null 2>&1; then
        
        aws ecr create-repository \
            --repository-name $repo_name \
            --image-scanning-configuration scanOnPush=true \
            --encryption-configuration encryptionType=AES256 \
            --profile $PROFILE \
            --region $REGION
        
        # Set lifecycle policy
        aws ecr put-lifecycle-policy \
            --repository-name $repo_name \
            --lifecycle-policy-text '{
                "rules": [
                    {
                        "rulePriority": 1,
                        "description": "Keep only 10 latest images",
                        "selection": {
                            "tagStatus": "any",
                            "countType": "imageCountMoreThan",
                            "countNumber": 10
                        },
                        "action": {
                            "type": "expire"
                        }
                    }
                ]
            }' \
            --profile $PROFILE \
            --region $REGION
        
        print_success "ECR repository created with lifecycle policy"
    else
        print_message "ECR repository already exists"
    fi
}

# Function to display deployment summary
display_summary() {
    print_success "=== DEPLOYMENT SUMMARY ==="
    echo -e "${BLUE}Stack Name:${NC} $STACK_NAME"
    echo -e "${BLUE}Region:${NC} $REGION"
    echo -e "${BLUE}Environment:${NC} $ENVIRONMENT"
    echo -e "${BLUE}Profile:${NC} $PROFILE"
    echo ""
    
    print_message "=== NEXT STEPS ==="
    echo "1. Update the ECS task definition with your account ID and region"
    echo "2. Build and push your Docker image to ECR"
    echo "3. Create the ECS service using the task definition"
    echo "4. Configure Route53 DNS records to point to the ALB"
    echo "5. Set up SSL certificate in AWS Certificate Manager"
    echo ""
    
    print_message "=== USEFUL COMMANDS ==="
    echo "Get DB endpoint:"
    echo "  aws cloudformation describe-stacks --stack-name $STACK_NAME --query 'Stacks[0].Outputs[?OutputKey==\`DatabaseEndpoint\`].OutputValue' --output text"
    echo ""
    echo "Get Redis endpoint:"
    echo "  aws cloudformation describe-stacks --stack-name $STACK_NAME --query 'Stacks[0].Outputs[?OutputKey==\`RedisEndpoint\`].OutputValue' --output text"
    echo ""
    echo "Get ALB DNS:"
    echo "  aws cloudformation describe-stacks --stack-name $STACK_NAME --query 'Stacks[0].Outputs[?OutputKey==\`LoadBalancerDNS\`].OutputValue' --output text"
}

# Main execution
main() {
    print_message "Starting AWS infrastructure deployment for IndianTradeMart"
    print_message "Environment: $ENVIRONMENT"
    print_message "Region: $REGION"
    print_message "Profile: $PROFILE"
    echo ""
    
    # Pre-deployment checks
    check_aws_cli
    validate_template
    
    # Deploy infrastructure
    deploy_stack
    
    # Post-deployment setup
    setup_ssm_parameters
    create_ecr_repository
    
    # Display results
    get_stack_outputs
    display_summary
    
    print_success "Infrastructure deployment completed successfully!"
}

# Script entry point
if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
    main "$@"
fi