#!/bin/bash

# =============================================================================
# AWS ECS Service Deployment Script
# =============================================================================

set -e

# Configuration
STACK_NAME="itech-infrastructure"
SERVICE_NAME="itech-backend-service"
REGION=${AWS_REGION:-"ap-south-1"}
PROFILE=${AWS_PROFILE:-"default"}
TASK_FAMILY="itech-backend-task"
DESIRED_COUNT=${DESIRED_COUNT:-2}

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

# Function to get stack outputs
get_stack_outputs() {
    print_message "Retrieving infrastructure stack outputs..."
    
    VPC_ID=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'Stacks[0].Outputs[?OutputKey==`VPCId`].OutputValue' \
        --output text)
    
    PRIVATE_SUBNET_1=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'Stacks[0].Outputs[?OutputKey==`PrivateSubnet1Id`].OutputValue' \
        --output text)
    
    PRIVATE_SUBNET_2=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'Stacks[0].Outputs[?OutputKey==`PrivateSubnet2Id`].OutputValue' \
        --output text)
    
    ECS_CLUSTER_NAME=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'Stacks[0].Outputs[?OutputKey==`ECSClusterName`].OutputValue' \
        --output text)
    
    TARGET_GROUP_ARN=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'Stacks[0].Outputs[?OutputKey==`ALBTargetGroupArn`].OutputValue' \
        --output text 2>/dev/null || echo "")
    
    SECURITY_GROUP_ID=$(aws ec2 describe-security-groups \
        --filters "Name=group-name,Values=${STACK_NAME}-ecs-sg" \
        --profile $PROFILE \
        --region $REGION \
        --query 'SecurityGroups[0].GroupId' \
        --output text)
    
    if [ -z "$VPC_ID" ] || [ -z "$PRIVATE_SUBNET_1" ] || [ -z "$PRIVATE_SUBNET_2" ] || [ -z "$ECS_CLUSTER_NAME" ]; then
        print_error "Failed to retrieve required infrastructure outputs"
        exit 1
    fi
    
    print_success "Infrastructure outputs retrieved successfully"
}

# Function to get latest task definition
get_latest_task_definition() {
    print_message "Getting latest task definition..."
    
    LATEST_TASK_DEFINITION=$(aws ecs describe-task-definition \
        --task-definition $TASK_FAMILY \
        --profile $PROFILE \
        --region $REGION \
        --query 'taskDefinition.taskDefinitionArn' \
        --output text 2>/dev/null || echo "")
    
    if [ -z "$LATEST_TASK_DEFINITION" ]; then
        print_error "Task definition $TASK_FAMILY not found. Please register it first."
        exit 1
    fi
    
    print_success "Latest task definition: $LATEST_TASK_DEFINITION"
}

# Function to check if service exists
service_exists() {
    aws ecs describe-services \
        --cluster $ECS_CLUSTER_NAME \
        --services $SERVICE_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'services[0].serviceName' \
        --output text 2>/dev/null | grep -q $SERVICE_NAME
}

# Function to create ECS service
create_service() {
    print_message "Creating ECS service..."
    
    # Prepare service configuration
    SERVICE_CONFIG='{
        "serviceName": "'$SERVICE_NAME'",
        "cluster": "'$ECS_CLUSTER_NAME'",
        "taskDefinition": "'$LATEST_TASK_DEFINITION'",
        "desiredCount": '$DESIRED_COUNT',
        "launchType": "FARGATE",
        "platformVersion": "LATEST",
        "networkConfiguration": {
            "awsvpcConfiguration": {
                "subnets": ["'$PRIVATE_SUBNET_1'", "'$PRIVATE_SUBNET_2'"],
                "securityGroups": ["'$SECURITY_GROUP_ID'"],
                "assignPublicIp": "DISABLED"
            }
        },
        "deploymentConfiguration": {
            "maximumPercent": 200,
            "minimumHealthyPercent": 100,
            "deploymentCircuitBreaker": {
                "enable": true,
                "rollback": true
            }
        },
        "healthCheckGracePeriodSeconds": 120,
        "enableExecuteCommand": true,
        "propagateTags": "SERVICE",
        "tags": [
            {
                "key": "Environment",
                "value": "Production"
            },
            {
                "key": "Application",
                "value": "IndianTradeMart"
            },
            {
                "key": "Component",
                "value": "Backend"
            }
        ]
    }'
    
    # Add load balancer configuration if target group exists
    if [ -n "$TARGET_GROUP_ARN" ]; then
        SERVICE_CONFIG=$(echo $SERVICE_CONFIG | jq '. + {
            "loadBalancers": [
                {
                    "targetGroupArn": "'$TARGET_GROUP_ARN'",
                    "containerName": "itech-backend",
                    "containerPort": 8080
                }
            ]
        }')
    fi
    
    # Create the service
    echo $SERVICE_CONFIG | aws ecs create-service \
        --cli-input-json file:///dev/stdin \
        --profile $PROFILE \
        --region $REGION
    
    if [ $? -eq 0 ]; then
        print_success "ECS service created successfully"
    else
        print_error "Failed to create ECS service"
        exit 1
    fi
}

# Function to update ECS service
update_service() {
    print_message "Updating ECS service..."
    
    aws ecs update-service \
        --cluster $ECS_CLUSTER_NAME \
        --service $SERVICE_NAME \
        --task-definition $LATEST_TASK_DEFINITION \
        --desired-count $DESIRED_COUNT \
        --profile $PROFILE \
        --region $REGION
    
    if [ $? -eq 0 ]; then
        print_success "ECS service updated successfully"
    else
        print_error "Failed to update ECS service"
        exit 1
    fi
}

# Function to wait for service deployment to complete
wait_for_deployment() {
    print_message "Waiting for service deployment to complete..."
    
    aws ecs wait services-stable \
        --cluster $ECS_CLUSTER_NAME \
        --services $SERVICE_NAME \
        --profile $PROFILE \
        --region $REGION
    
    if [ $? -eq 0 ]; then
        print_success "Service deployment completed successfully"
    else
        print_error "Service deployment failed or timed out"
        exit 1
    fi
}

# Function to get service status
get_service_status() {
    print_message "Getting service status..."
    
    aws ecs describe-services \
        --cluster $ECS_CLUSTER_NAME \
        --services $SERVICE_NAME \
        --profile $PROFILE \
        --region $REGION \
        --query 'services[0].{ServiceName:serviceName,Status:status,RunningCount:runningCount,DesiredCount:desiredCount,TaskDefinition:taskDefinition}' \
        --output table
}

# Function to get running tasks
get_running_tasks() {
    print_message "Getting running tasks..."
    
    TASK_ARNS=$(aws ecs list-tasks \
        --cluster $ECS_CLUSTER_NAME \
        --service-name $SERVICE_NAME \
        --desired-status RUNNING \
        --profile $PROFILE \
        --region $REGION \
        --query 'taskArns' \
        --output text)
    
    if [ -n "$TASK_ARNS" ]; then
        aws ecs describe-tasks \
            --cluster $ECS_CLUSTER_NAME \
            --tasks $TASK_ARNS \
            --profile $PROFILE \
            --region $REGION \
            --query 'tasks[].{TaskArn:taskArn,LastStatus:lastStatus,HealthStatus:healthStatus,CreatedAt:createdAt}' \
            --output table
    else
        print_message "No running tasks found"
    fi
}

# Function to setup auto scaling
setup_auto_scaling() {
    print_message "Setting up auto scaling..."
    
    # Register scalable target
    aws application-autoscaling register-scalable-target \
        --service-namespace ecs \
        --scalable-dimension ecs:service:DesiredCount \
        --resource-id service/$ECS_CLUSTER_NAME/$SERVICE_NAME \
        --min-capacity 1 \
        --max-capacity 10 \
        --profile $PROFILE \
        --region $REGION 2>/dev/null || print_message "Scalable target already exists"
    
    # Create scaling policy
    aws application-autoscaling put-scaling-policy \
        --policy-name "${SERVICE_NAME}-cpu-scaling-policy" \
        --service-namespace ecs \
        --scalable-dimension ecs:service:DesiredCount \
        --resource-id service/$ECS_CLUSTER_NAME/$SERVICE_NAME \
        --policy-type TargetTrackingScaling \
        --target-tracking-scaling-policy-configuration '{
            "TargetValue": 70.0,
            "PredefinedMetricSpecification": {
                "PredefinedMetricType": "ECSServiceAverageCPUUtilization"
            },
            "ScaleOutCooldown": 300,
            "ScaleInCooldown": 300
        }' \
        --profile $PROFILE \
        --region $REGION 2>/dev/null || print_message "Scaling policy already exists"
    
    print_success "Auto scaling configured"
}

# Function to display deployment summary
display_summary() {
    print_success "=== DEPLOYMENT SUMMARY ==="
    echo -e "${BLUE}Service Name:${NC} $SERVICE_NAME"
    echo -e "${BLUE}Cluster:${NC} $ECS_CLUSTER_NAME"
    echo -e "${BLUE}Task Definition:${NC} $LATEST_TASK_DEFINITION"
    echo -e "${BLUE}Desired Count:${NC} $DESIRED_COUNT"
    echo -e "${BLUE}Region:${NC} $REGION"
    echo ""
    
    print_message "=== SERVICE STATUS ==="
    get_service_status
    echo ""
    
    print_message "=== RUNNING TASKS ==="
    get_running_tasks
    echo ""
    
    print_message "=== USEFUL COMMANDS ==="
    echo "Monitor service:"
    echo "  aws ecs describe-services --cluster $ECS_CLUSTER_NAME --services $SERVICE_NAME"
    echo ""
    echo "View service events:"
    echo "  aws ecs describe-services --cluster $ECS_CLUSTER_NAME --services $SERVICE_NAME --query 'services[0].events[0:5]'"
    echo ""
    echo "View logs:"
    echo "  aws logs tail /aws/ecs/itech-backend --follow"
    echo ""
    echo "Scale service:"
    echo "  aws ecs update-service --cluster $ECS_CLUSTER_NAME --service $SERVICE_NAME --desired-count <count>"
}

# Main execution
main() {
    print_message "Starting ECS service deployment for IndianTradeMart Backend"
    print_message "Service: $SERVICE_NAME"
    print_message "Cluster: $ECS_CLUSTER_NAME"
    print_message "Desired Count: $DESIRED_COUNT"
    print_message "Region: $REGION"
    echo ""
    
    # Get infrastructure details
    get_stack_outputs
    get_latest_task_definition
    
    # Deploy or update service
    if service_exists; then
        print_message "Service exists. Updating service..."
        update_service
    else
        print_message "Service does not exist. Creating new service..."
        create_service
        setup_auto_scaling
    fi
    
    # Wait for deployment and show status
    wait_for_deployment
    display_summary
    
    print_success "ECS service deployment completed successfully!"
}

# Script usage information
show_usage() {
    echo "Usage: $0 [OPTIONS]"
    echo ""
    echo "Options:"
    echo "  -s, --service SERVICE    Service name (default: itech-backend-service)"
    echo "  -c, --count COUNT        Desired task count (default: 2)"
    echo "  -r, --region REGION      AWS region (default: ap-south-1)"
    echo "  -p, --profile PROFILE    AWS profile (default: default)"
    echo "  -h, --help               Show this help message"
    echo ""
    echo "Environment Variables:"
    echo "  AWS_REGION              AWS region"
    echo "  AWS_PROFILE             AWS profile"
    echo "  DESIRED_COUNT           Desired task count"
}

# Parse command line arguments
while [[ $# -gt 0 ]]; do
    case $1 in
        -s|--service)
            SERVICE_NAME="$2"
            shift 2
            ;;
        -c|--count)
            DESIRED_COUNT="$2"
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

# Check if jq is installed (needed for JSON manipulation)
if ! command -v jq &> /dev/null; then
    print_error "jq is not installed. Please install jq first."
    print_message "Install jq: https://stedolan.github.io/jq/download/"
    exit 1
fi

# Script entry point
if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
    main "$@"
fi