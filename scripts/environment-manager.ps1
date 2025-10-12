# =============================================================================
# IndianTradeMart Environment Management Script (PowerShell)
# =============================================================================
# Comprehensive utilities for environment switching, database management,
# backup/restore operations, and infrastructure management

param(
    [Parameter(Mandatory=$false)]
    [ValidateSet("dev", "staging", "prod")]
    [string]$Environment = "dev",
    
    [Parameter(Mandatory=$false)]
    [ValidateSet("switch", "deploy", "backup", "restore", "migrate", "logs", "scale", "status", "cleanup", "health")]
    [string]$Action = "status",
    
    [Parameter(Mandatory=$false)]
    [string]$BackupFile = "",
    
    [Parameter(Mandatory=$false)]
    [int]$ScaleCount = 2,
    
    [Parameter(Mandatory=$false)]
    [switch]$Force = $false,
    
    [Parameter(Mandatory=$false)]
    [switch]$VerboseOutput = $false
)

# Configuration
$PROJECT_NAME = "indiantrademart"
$AWS_REGION = "ap-south-1"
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

function Test-Command {
    param([string]$Command)
    try {
        Get-Command $Command -ErrorAction Stop | Out-Null
        return $true
    } catch {
        return $false
    }
}

function Get-StackOutputs {
    param([string]$StackName)
    try {
        $outputs = aws cloudformation describe-stacks --stack-name $StackName --query 'Stacks[0].Outputs' --region $AWS_REGION 2>$null | ConvertFrom-Json
        return $outputs
    } catch {
        return $null
    }
}

function Get-StackOutput {
    param([string]$StackName, [string]$OutputKey)
    $outputs = Get-StackOutputs -StackName $StackName
    if ($outputs) {
        $output = $outputs | Where-Object { $_.OutputKey -eq $OutputKey }
        return $output.OutputValue
    }
    return $null
}

# =============================================================================
# Pre-execution Checks
# =============================================================================

function Test-Prerequisites {
    Write-Header "🔍 Checking Prerequisites"
    
    $commands = @("aws", "docker", "kubectl")
    foreach ($cmd in $commands) {
        if (Test-Command $cmd) {
            Write-Success "$cmd is available"
        } else {
            Write-Warning "$cmd is not available (some features may not work)"
        }
    }
    
    Write-Step "Checking AWS credentials..."
    try {
        $identity = aws sts get-caller-identity 2>$null | ConvertFrom-Json
        Write-Success "AWS credentials configured for account: $($identity.Account)"
    } catch {
        Write-Error "AWS credentials not configured. Please run 'aws configure' first."
    }
    
    Write-Step "Checking Docker daemon..."
    try {
        docker info 2>$null | Out-Null
        Write-Success "Docker daemon is running"
    } catch {
        Write-Warning "Docker daemon is not running (container operations will fail)"
    }
}

# =============================================================================
# Environment Management
# =============================================================================

function Switch-Environment {
    param([string]$TargetEnv)
    
    Write-Header "🔄 Switching to $TargetEnv Environment"
    
    # Update environment configuration
    $envConfig = @{
        ENVIRONMENT = $TargetEnv
        AWS_REGION = $AWS_REGION
        PROJECT_NAME = $PROJECT_NAME
        STACK_NAME = "$PROJECT_NAME-$TargetEnv-infrastructure"
    }
    
    # Save environment configuration
    $configPath = "$PROJECT_ROOT\.env.$TargetEnv"
    $envConfig.GetEnumerator() | ForEach-Object {
        "$($_.Key)=$($_.Value)"
    } | Out-File -FilePath $configPath -Encoding UTF8
    
    # Update current environment symlink
    $currentEnvPath = "$PROJECT_ROOT\.env.current"
    if (Test-Path $currentEnvPath) {
        Remove-Item $currentEnvPath -Force
    }
    New-Item -ItemType SymbolicLink -Path $currentEnvPath -Target ".env.$TargetEnv" -Force | Out-Null
    
    Write-Success "Environment switched to $TargetEnv"
    Write-Host "Configuration saved to: $configPath" -ForegroundColor $Colors.Blue
}

function Get-EnvironmentStatus {
    Write-Header "📊 Environment Status: $Environment"
    
    $stackName = "$PROJECT_NAME-$Environment-infrastructure"
    
    Write-Step "Checking CloudFormation stack status..."
    try {
        $stackStatus = aws cloudformation describe-stacks --stack-name $stackName --query 'Stacks[0].StackStatus' --output text --region $AWS_REGION 2>$null
        if ($stackStatus) {
            Write-Success "Stack Status: $stackStatus"
        } else {
            Write-Warning "Stack not found: $stackName"
            return
        }
    } catch {
        Write-Warning "Stack not found or inaccessible: $stackName"
        return
    }
    
    Write-Step "Getting infrastructure details..."
    $outputs = Get-StackOutputs -StackName $stackName
    
    if ($outputs) {
        Write-Host "`n📋 Infrastructure Details:" -ForegroundColor $Colors.Purple
        foreach ($output in $outputs) {
            $key = $output.OutputKey
            $value = $output.OutputValue
            Write-Host "  • $key`: $value" -ForegroundColor $Colors.Blue
        }
    }
    
    # Check ECS service status
    $clusterName = Get-StackOutput -StackName $stackName -OutputKey "ECSClusterName"
    $serviceName = Get-StackOutput -StackName $stackName -OutputKey "ECSServiceName"
    
    if ($clusterName -and $serviceName) {
        Write-Step "Checking ECS service status..."
        try {
            $serviceInfo = aws ecs describe-services --cluster $clusterName --services $serviceName --region $AWS_REGION 2>$null | ConvertFrom-Json
            $service = $serviceInfo.services[0]
            
            Write-Host "`n🐳 ECS Service Details:" -ForegroundColor $Colors.Purple
            Write-Host "  • Running Tasks: $($service.runningCount)" -ForegroundColor $Colors.Blue
            Write-Host "  • Desired Tasks: $($service.desiredCount)" -ForegroundColor $Colors.Blue
            Write-Host "  • Pending Tasks: $($service.pendingCount)" -ForegroundColor $Colors.Blue
            Write-Host "  • Service Status: $($service.status)" -ForegroundColor $Colors.Blue
        } catch {
            Write-Warning "Could not retrieve ECS service information"
        }
    }
}

# =============================================================================
# Database Management
# =============================================================================

function Invoke-DatabaseMigration {
    Write-Header "🗄️ Database Migration: $Environment"
    
    $stackName = "$PROJECT_NAME-$Environment-infrastructure"
    $dbEndpoint = Get-StackOutput -StackName $stackName -OutputKey "DatabaseEndpoint"
    
    if (-not $dbEndpoint) {
        Write-Error "Could not retrieve database endpoint for $Environment environment"
    }
    
    Write-Step "Running database migrations..."
    
    # Get database credentials from SSM
    $dbUrl = aws ssm get-parameter --name "/indiantrademart/$Environment/database/url" --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION 2>$null
    $dbUsername = aws ssm get-parameter --name "/indiantrademart/$Environment/database/username" --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION 2>$null
    $dbPassword = aws ssm get-parameter --name "/indiantrademart/$Environment/database/password" --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION 2>$null
    
    if (-not ($dbUrl -and $dbUsername -and $dbPassword)) {
        Write-Error "Could not retrieve database credentials from SSM"
    }
    
    # Run migrations using Maven
    $env:SPRING_DATASOURCE_URL = $dbUrl
    $env:SPRING_DATASOURCE_USERNAME = $dbUsername
    $env:SPRING_DATASOURCE_PASSWORD = $dbPassword
    $env:SPRING_PROFILES_ACTIVE = $Environment
    
    try {
        Set-Location $PROJECT_ROOT
        & mvn flyway:migrate -Dspring.profiles.active=$Environment
        Write-Success "Database migration completed"
    } catch {
        Write-Error "Database migration failed: $($_.Exception.Message)"
    } finally {
        # Clean up environment variables
        Remove-Item env:SPRING_DATASOURCE_URL -ErrorAction SilentlyContinue
        Remove-Item env:SPRING_DATASOURCE_USERNAME -ErrorAction SilentlyContinue
        Remove-Item env:SPRING_DATASOURCE_PASSWORD -ErrorAction SilentlyContinue
        Remove-Item env:SPRING_PROFILES_ACTIVE -ErrorAction SilentlyContinue
    }
}

function Backup-Database {
    param([string]$OutputFile)
    
    Write-Header "💾 Database Backup: $Environment"
    
    if (-not $OutputFile) {
        $timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
        $OutputFile = "$PROJECT_ROOT/backups/$PROJECT_NAME-$Environment-$timestamp.sql"
    }
    
    # Ensure backup directory exists
    $backupDir = Split-Path -Parent $OutputFile
    if (-not (Test-Path $backupDir)) {
        New-Item -ItemType Directory -Path $backupDir -Force | Out-Null
    }
    
    $stackName = "$PROJECT_NAME-$Environment-infrastructure"
    $dbEndpoint = Get-StackOutput -StackName $stackName -OutputKey "DatabaseEndpoint"
    
    if (-not $dbEndpoint) {
        Write-Error "Could not retrieve database endpoint for $Environment environment"
    }
    
    # Get database credentials
    $dbUsername = aws ssm get-parameter --name "/indiantrademart/$Environment/database/username" --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION 2>$null
    $dbPassword = aws ssm get-parameter --name "/indiantrademart/$Environment/database/password" --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION 2>$null
    
    if (-not ($dbUsername -and $dbPassword)) {
        Write-Error "Could not retrieve database credentials from SSM"
    }
    
    if (-not (Confirm-Action "This will create a backup of the $Environment database. Continue?")) {
        Write-Warning "Backup cancelled"
        return
    }
    
    Write-Step "Creating database backup..."
    try {
        # Use mysqldump to create backup
        $mysqldumpArgs = @(
            "--host=$dbEndpoint",
            "--user=$dbUsername",
            "--password=$dbPassword",
            "--single-transaction",
            "--routines",
            "--triggers",
            "indiantrademart"
        )
        
        & mysqldump $mysqldumpArgs > $OutputFile
        
        # Compress the backup
        $compressedFile = "$OutputFile.gz"
        & gzip $OutputFile
        
        Write-Success "Database backup created: $compressedFile"
        Write-Host "Backup size: $((Get-Item $compressedFile).Length / 1MB) MB" -ForegroundColor $Colors.Blue
    } catch {
        Write-Error "Database backup failed: $($_.Exception.Message)"
    }
}

function Restore-Database {
    param([string]$BackupFile)
    
    Write-Header "🔄 Database Restore: $Environment"
    
    if (-not (Test-Path $BackupFile)) {
        Write-Error "Backup file not found: $BackupFile"
    }
    
    Write-Warning "This will REPLACE all data in the $Environment database!"
    if (-not (Confirm-Action "Are you absolutely sure you want to restore from $BackupFile?")) {
        Write-Warning "Restore cancelled"
        return
    }
    
    $stackName = "$PROJECT_NAME-$Environment-infrastructure"
    $dbEndpoint = Get-StackOutput -StackName $stackName -OutputKey "DatabaseEndpoint"
    
    if (-not $dbEndpoint) {
        Write-Error "Could not retrieve database endpoint for $Environment environment"
    }
    
    # Get database credentials
    $dbUsername = aws ssm get-parameter --name "/indiantrademart/$Environment/database/username" --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION 2>$null
    $dbPassword = aws ssm get-parameter --name "/indiantrademart/$Environment/database/password" --with-decryption --query 'Parameter.Value' --output text --region $AWS_REGION 2>$null
    
    Write-Step "Restoring database from backup..."
    try {
        # Decompress if needed
        $sqlFile = $BackupFile
        if ($BackupFile.EndsWith(".gz")) {
            Write-Step "Decompressing backup file..."
            $sqlFile = $BackupFile -replace "\.gz$", ""
            & gunzip -c $BackupFile > $sqlFile
        }
        
        # Restore database
        $mysqlArgs = @(
            "--host=$dbEndpoint",
            "--user=$dbUsername",
            "--password=$dbPassword",
            "indiantrademart"
        )
        
        Get-Content $sqlFile | & mysql $mysqlArgs
        
        Write-Success "Database restore completed"
        
        # Clean up temporary file
        if ($BackupFile.EndsWith(".gz") -and (Test-Path $sqlFile)) {
            Remove-Item $sqlFile -Force
        }
    } catch {
        Write-Error "Database restore failed: $($_.Exception.Message)"
    }
}

# =============================================================================
# Service Management
# =============================================================================

function Scale-Service {
    param([int]$Count)
    
    Write-Header "📈 Scaling Service: $Environment"
    
    $stackName = "$PROJECT_NAME-$Environment-infrastructure"
    $clusterName = Get-StackOutput -StackName $stackName -OutputKey "ECSClusterName"
    $serviceName = Get-StackOutput -StackName $stackName -OutputKey "ECSServiceName"
    
    if (-not ($clusterName -and $serviceName)) {
        Write-Error "Could not retrieve ECS cluster or service information"
    }
    
    Write-Step "Scaling service to $Count tasks..."
    try {
        aws ecs update-service --cluster $clusterName --service $serviceName --desired-count $Count --region $AWS_REGION | Out-Null
        Write-Success "Service scaling initiated. New desired count: $Count"
        
        Write-Step "Waiting for service to stabilize..."
        aws ecs wait services-stable --cluster $clusterName --services $serviceName --region $AWS_REGION
        Write-Success "Service scaling completed"
    } catch {
        Write-Error "Service scaling failed: $($_.Exception.Message)"
    }
}

function Get-ServiceLogs {
    Write-Header "📜 Service Logs: $Environment"
    
    $stackName = "$PROJECT_NAME-$Environment-infrastructure"
    $logGroup = "/ecs/$PROJECT_NAME-$Environment"
    
    Write-Step "Fetching recent logs..."
    try {
        aws logs tail $logGroup --follow --region $AWS_REGION
    } catch {
        Write-Error "Failed to fetch logs: $($_.Exception.Message)"
    }
}

function Test-ServiceHealth {
    Write-Header "🏥 Health Check: $Environment"
    
    $stackName = "$PROJECT_NAME-$Environment-infrastructure"
    $appUrl = Get-StackOutput -StackName $stackName -OutputKey "ApplicationURL"
    
    if (-not $appUrl) {
        Write-Error "Could not retrieve application URL"
    }
    
    Write-Step "Checking application health..."
    try {
        $healthUrl = "$appUrl/actuator/health"
        $response = Invoke-RestMethod -Uri $healthUrl -Method Get -TimeoutSec 30
        
        if ($response.status -eq "UP") {
            Write-Success "Application is healthy"
            Write-Host "Health details:" -ForegroundColor $Colors.Purple
            $response | ConvertTo-Json -Depth 3 | Write-Host -ForegroundColor $Colors.Blue
        } else {
            Write-Warning "Application health check failed"
            $response | ConvertTo-Json -Depth 3 | Write-Host -ForegroundColor $Colors.Yellow
        }
    } catch {
        Write-Error "Health check failed: $($_.Exception.Message)"
    }
}

# =============================================================================
# Cleanup Operations
# =============================================================================

function Invoke-Cleanup {
    Write-Header "🧹 Environment Cleanup: $Environment"
    
    if (-not (Confirm-Action "This will clean up unused resources in $Environment. Continue?")) {
        Write-Warning "Cleanup cancelled"
        return
    }
    
    Write-Step "Cleaning up old ECR images..."
    try {
        $images = aws ecr list-images --repository-name itech-backend --filter tagStatus=UNTAGGED --region $AWS_REGION 2>$null | ConvertFrom-Json
        if ($images.imageIds.Count -gt 0) {
            $imageIds = $images.imageIds | ConvertTo-Json -Compress
            aws ecr batch-delete-image --repository-name itech-backend --image-ids $imageIds --region $AWS_REGION | Out-Null
            Write-Success "Cleaned up $($images.imageIds.Count) untagged images"
        } else {
            Write-Success "No untagged images to clean up"
        }
    } catch {
        Write-Warning "ECR cleanup failed: $($_.Exception.Message)"
    }
    
    Write-Step "Cleaning up old log streams..."
    try {
        $logGroup = "/ecs/$PROJECT_NAME-$Environment"
        $cutoffDate = (Get-Date).AddDays(-7).ToUniversalTime()
        $cutoffTimestamp = [Math]::Floor(($cutoffDate - (Get-Date "1970-01-01")).TotalMilliseconds)
        
        $oldStreams = aws logs describe-log-streams --log-group-name $logGroup --order-by LastEventTime --region $AWS_REGION 2>$null | ConvertFrom-Json
        $streamsToDelete = $oldStreams.logStreams | Where-Object { $_.lastEventTime -lt $cutoffTimestamp }
        
        foreach ($stream in $streamsToDelete) {
            aws logs delete-log-stream --log-group-name $logGroup --log-stream-name $stream.logStreamName --region $AWS_REGION 2>$null
        }
        
        Write-Success "Cleaned up $($streamsToDelete.Count) old log streams"
    } catch {
        Write-Warning "Log stream cleanup failed: $($_.Exception.Message)"
    }
    
    Write-Success "Cleanup completed"
}

# =============================================================================
# Deployment Operations
# =============================================================================

function Deploy-Environment {
    Write-Header "🚀 Deploying Environment: $Environment"
    
    # Check if deployment script exists and run it
    $deployScript = switch ($Environment) {
        "staging" { "$SCRIPT_DIR/deploy-staging.sh" }
        "prod" { "$SCRIPT_DIR/deploy-infrastructure.sh" }
        default { "$SCRIPT_DIR/deploy-infrastructure.sh" }
    }
    
    if (Test-Path $deployScript) {
        Write-Step "Running deployment script: $deployScript"
        if ($deployScript.EndsWith(".sh")) {
            # Run bash script
            & bash $deployScript
        } else {
            # Run PowerShell script
            & $deployScript
        }
    } else {
        Write-Error "Deployment script not found: $deployScript"
    }
}

# =============================================================================
# Main Execution
# =============================================================================

function Main {
    Write-Host "IndianTradeMart Environment Manager" -ForegroundColor $Colors.Purple
    Write-Host "Environment: $Environment | Action: $Action`n" -ForegroundColor $Colors.Blue
    
    # Run prerequisites check
    Test-Prerequisites
    
    # Execute requested action
    switch ($Action) {
        "switch" {
            Switch-Environment -TargetEnv $Environment
        }
        "status" {
            Get-EnvironmentStatus
        }
        "deploy" {
            Deploy-Environment
        }
        "backup" {
            Backup-Database -OutputFile $BackupFile
        }
        "restore" {
            if (-not $BackupFile) {
                Write-Error "Backup file is required for restore operation. Use -BackupFile parameter."
            }
            Restore-Database -BackupFile $BackupFile
        }
        "migrate" {
            Invoke-DatabaseMigration
        }
        "logs" {
            Get-ServiceLogs
        }
        "scale" {
            Scale-Service -Count $ScaleCount
        }
        "health" {
            Test-ServiceHealth
        }
        "cleanup" {
            Invoke-Cleanup
        }
        default {
            Write-Error "Unknown action: $Action"
        }
    }
}

# =============================================================================
# Script Usage
# =============================================================================

function Show-Help {
    @"
IndianTradeMart Environment Manager

USAGE:
    .\environment-manager.ps1 -Environment <env> -Action <action> [options]

ENVIRONMENTS:
    dev         Development environment
    staging     Staging environment  
    prod        Production environment

ACTIONS:
    switch      Switch to specified environment
    status      Show environment status and details
    deploy      Deploy infrastructure to environment
    backup      Create database backup
    restore     Restore database from backup
    migrate     Run database migrations
    logs        View application logs
    scale       Scale service up/down
    health      Check application health
    cleanup     Clean up old resources

OPTIONS:
    -BackupFile <path>      Path to backup file (for restore action)
    -ScaleCount <number>    Number of tasks to scale to (default: 2)
    -Force                  Skip confirmation prompts
    -Verbose                Enable verbose output

EXAMPLES:
    # Switch to staging environment
    .\environment-manager.ps1 -Environment staging -Action switch
    
    # Check production status
    .\environment-manager.ps1 -Environment prod -Action status
    
    # Create staging backup
    .\environment-manager.ps1 -Environment staging -Action backup
    
    # Restore from backup
    .\environment-manager.ps1 -Environment prod -Action restore -BackupFile "backup.sql.gz"
    
    # Scale staging to 3 instances
    .\environment-manager.ps1 -Environment staging -Action scale -ScaleCount 3
    
    # View production logs
    .\environment-manager.ps1 -Environment prod -Action logs

"@ | Write-Host
}

# Show help if no parameters or help requested
if ($args -contains "-h" -or $args -contains "--help" -or $args -contains "help") {
    Show-Help
    exit 0
}

# Execute main function
try {
    Main
} catch {
    Write-Error "Script execution failed: $($_.Exception.Message)"
    if ($VerboseOutput) {
        Write-Host $_.Exception.StackTrace -ForegroundColor $Colors.Red
    }
    exit 1
}