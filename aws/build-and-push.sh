#!/bin/bash

# =============================================================================
# Docker Build and Push Script for AWS ECR
# =============================================================================

set -e

# Configuration
REGION=${AWS_REGION:-"ap-south-1"}
PROFILE=${AWS_PROFILE:-"default"}
REPOSITORY_NAME="itech-backend"
IMAGE_TAG=${IMAGE_TAG:-"latest"}
BUILD_NUMBER=${GITHUB_RUN_NUMBER:-$(date +%Y%m%d-%H%M%S)}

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

# Function to check prerequisites
check_prerequisites() {
    print_message "Checking prerequisites..."
    
    # Check Docker
    if ! command -v docker &> /dev/null; then
        print_error "Docker is not installed. Please install Docker first."
        exit 1
    fi
    
    # Check AWS CLI
    if ! command -v aws &> /dev/null; then
        print_error "AWS CLI is not installed. Please install it first."
        exit 1
    fi
    
    # Check if Docker daemon is running
    if ! docker info &> /dev/null; then
        print_error "Docker daemon is not running. Please start Docker."
        exit 1
    fi
    
    print_success "Prerequisites check passed"
}

# Function to get AWS account ID
get_account_id() {
    ACCOUNT_ID=$(aws sts get-caller-identity \
        --profile $PROFILE \
        --query Account \
        --output text)
    
    if [ -z "$ACCOUNT_ID" ]; then
        print_error "Failed to get AWS account ID"
        exit 1
    fi
    
    print_success "AWS Account ID: $ACCOUNT_ID"
}

# Function to authenticate Docker with ECR
ecr_login() {
    print_message "Authenticating Docker with ECR..."
    
    aws ecr get-login-password \
        --region $REGION \
        --profile $PROFILE | \
    docker login --username AWS --password-stdin \
        $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com
    
    if [ $? -eq 0 ]; then
        print_success "Docker authentication with ECR successful"
    else
        print_error "Docker authentication with ECR failed"
        exit 1
    fi
}

# Function to ensure ECR repository exists
ensure_ecr_repository() {
    print_message "Checking if ECR repository exists..."
    
    if ! aws ecr describe-repositories \
        --repository-names $REPOSITORY_NAME \
        --region $REGION \
        --profile $PROFILE &> /dev/null; then
        
        print_message "Creating ECR repository..."
        aws ecr create-repository \
            --repository-name $REPOSITORY_NAME \
            --image-scanning-configuration scanOnPush=true \
            --encryption-configuration encryptionType=AES256 \
            --region $REGION \
            --profile $PROFILE
        
        print_success "ECR repository created"
    else
        print_success "ECR repository exists"
    fi
}

# Function to build Docker image
build_image() {
    print_message "Building Docker image..."
    
    # Change to the directory containing Dockerfile
    cd "$(dirname "$0")/.."
    
    # Build the image with multiple tags
    docker build \
        --platform linux/amd64 \
        --build-arg BUILD_DATE=$(date -u +'%Y-%m-%dT%H:%M:%SZ') \
        --build-arg VCS_REF=$(git rev-parse --short HEAD 2>/dev/null || echo "unknown") \
        --build-arg BUILD_NUMBER=$BUILD_NUMBER \
        -t $REPOSITORY_NAME:$IMAGE_TAG \
        -t $REPOSITORY_NAME:$BUILD_NUMBER \
        -t $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$IMAGE_TAG \
        -t $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$BUILD_NUMBER \
        .
    
    if [ $? -eq 0 ]; then
        print_success "Docker image built successfully"
    else
        print_error "Docker image build failed"
        exit 1
    fi
}

# Function to scan image for vulnerabilities (optional)
scan_image() {
    if command -v trivy &> /dev/null; then
        print_message "Scanning image for vulnerabilities with Trivy..."
        trivy image --exit-code 1 --severity HIGH,CRITICAL $REPOSITORY_NAME:$IMAGE_TAG
        
        if [ $? -eq 0 ]; then
            print_success "Security scan passed"
        else
            print_warning "Security scan found issues, but continuing deployment"
        fi
    else
        print_message "Trivy not installed, skipping security scan"
    fi
}

# Function to push image to ECR
push_image() {
    print_message "Pushing Docker image to ECR..."
    
    # Push latest tag
    docker push $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$IMAGE_TAG
    
    # Push build number tag
    docker push $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$BUILD_NUMBER
    
    if [ $? -eq 0 ]; then
        print_success "Docker image pushed successfully"
    else
        print_error "Docker image push failed"
        exit 1
    fi
}

# Function to cleanup local images (optional)
cleanup_local_images() {
    if [ "$CLEANUP_LOCAL" = "true" ]; then
        print_message "Cleaning up local images..."
        
        docker rmi $REPOSITORY_NAME:$IMAGE_TAG 2>/dev/null || true
        docker rmi $REPOSITORY_NAME:$BUILD_NUMBER 2>/dev/null || true
        docker rmi $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$IMAGE_TAG 2>/dev/null || true
        docker rmi $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$BUILD_NUMBER 2>/dev/null || true
        
        print_success "Local images cleaned up"
    fi
}

# Function to display build summary
display_summary() {
    print_success "=== BUILD AND PUSH SUMMARY ==="
    echo -e "${BLUE}Repository:${NC} $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME"
    echo -e "${BLUE}Image Tags:${NC} $IMAGE_TAG, $BUILD_NUMBER"
    echo -e "${BLUE}Region:${NC} $REGION"
    echo -e "${BLUE}Build Number:${NC} $BUILD_NUMBER"
    echo ""
    
    print_message "=== NEXT STEPS ==="
    echo "1. Update your ECS task definition with the new image URI:"
    echo "   $ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$BUILD_NUMBER"
    echo ""
    echo "2. Deploy the updated task definition to your ECS service"
    echo ""
    echo "3. Monitor the deployment in the AWS ECS console"
    echo ""
    
    print_message "=== IMAGE URI ==="
    echo "$ACCOUNT_ID.dkr.ecr.$REGION.amazonaws.com/$REPOSITORY_NAME:$BUILD_NUMBER"
}

# Function to update ECS task definition (optional)
update_task_definition() {
    if [ "$UPDATE_TASK_DEFINITION" = "true" ]; then
        print_message "Updating ECS task definition..."
        
        TASK_DEFINITION_FILE="aws/ecs-task-definition.json"
        
        if [ -f "$TASK_DEFINITION_FILE" ]; then
            # Create a temporary file with updated image URI
            sed "s|YOUR_ACCOUNT_ID|$ACCOUNT_ID|g; s|YOUR_REGION|$REGION|g; s|:latest|:$BUILD_NUMBER|g" \
                $TASK_DEFINITION_FILE > /tmp/updated-task-definition.json
            
            # Register the new task definition
            aws ecs register-task-definition \
                --cli-input-json file:///tmp/updated-task-definition.json \
                --region $REGION \
                --profile $PROFILE
            
            # Clean up temporary file
            rm /tmp/updated-task-definition.json
            
            print_success "ECS task definition updated"
        else
            print_warning "Task definition file not found: $TASK_DEFINITION_FILE"
        fi
    fi
}

# Main execution
main() {
    print_message "Starting Docker build and push for IndianTradeMart Backend"
    print_message "Repository: $REPOSITORY_NAME"
    print_message "Image Tag: $IMAGE_TAG"
    print_message "Build Number: $BUILD_NUMBER"
    print_message "Region: $REGION"
    echo ""
    
    # Execute build and push pipeline
    check_prerequisites
    get_account_id
    ecr_login
    ensure_ecr_repository
    build_image
    scan_image
    push_image
    update_task_definition
    cleanup_local_images
    display_summary
    
    print_success "Build and push completed successfully!"
}

# Script usage information
show_usage() {
    echo "Usage: $0 [OPTIONS]"
    echo ""
    echo "Options:"
    echo "  -t, --tag TAG          Docker image tag (default: latest)"
    echo "  -r, --region REGION    AWS region (default: ap-south-1)"
    echo "  -p, --profile PROFILE  AWS profile (default: default)"
    echo "  -c, --cleanup          Cleanup local images after push"
    echo "  -u, --update-task      Update ECS task definition"
    echo "  -h, --help             Show this help message"
    echo ""
    echo "Environment Variables:"
    echo "  AWS_REGION            AWS region"
    echo "  AWS_PROFILE           AWS profile"
    echo "  IMAGE_TAG             Docker image tag"
    echo "  GITHUB_RUN_NUMBER     Build number (used in CI/CD)"
    echo "  CLEANUP_LOCAL         Set to 'true' to cleanup local images"
    echo "  UPDATE_TASK_DEFINITION Set to 'true' to update task definition"
}

# Parse command line arguments
while [[ $# -gt 0 ]]; do
    case $1 in
        -t|--tag)
            IMAGE_TAG="$2"
            shift 2
            ;;
        -r|--region)
            REGION="$2"
            shift 2
            ;;
        -p|--profile)
            PROFILE="$2"
            shift 2
            ;;
        -c|--cleanup)
            CLEANUP_LOCAL="true"
            shift
            ;;
        -u|--update-task)
            UPDATE_TASK_DEFINITION="true"
            shift
            ;;
        -h|--help)
            show_usage
            exit 0
            ;;
        *)
            print_error "Unknown option: $1"
            show_usage
            exit 1
            ;;
    esac
done

# Script entry point
if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
    main "$@"
fi