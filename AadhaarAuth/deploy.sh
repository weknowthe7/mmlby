#!/bin/bash

# Configuration
REPO_URL="https://github.com/alphawarenext/aadharkyc.git"
PROJECT_DIR="/home/ubuntu/aadharkyc"
IMAGE_NAME="aadharkyc"
CONTAINER_NAME="aadharkyc"
DOCKERFILE_DIR="/home/ubuntu/aadharkyc/AadhaarAuth/"
DOCKERFILE_PATH="/home/ubuntu/aadharkyc/AadhaarAuth/dockerfile"  # Adjust if Dockerfile is in a different location
BRANCH_NAME="development"

# GitHub Token (should be stored in an environment variable for security)
GITHUB_TOKEN=$GITHUB_TOKEN

function pull_latest_code {
    echo "Pulling latest code from GitHub..."
    if [ ! -d "$PROJECT_DIR" ]; then
       sudo git clone -b "$BRANCH_NAME" "https://${GITHUB_TOKEN}@${REPO_URL#https://}" "$PROJECT_DIR"
    else
        cd "$PROJECT_DIR" || exit
       sudo git fetch origin
       sudo git checkout "$BRANCH_NAME"
       sudo git pull "https://${GITHUB_TOKEN}@${REPO_URL#https://}" "$BRANCH_NAME"
    fi
}

function build_docker_image {
    echo "Building Docker image..."
    cd "$DOCKERFILE_DIR"|| exit
    sudo docker build -t "$IMAGE_NAME" -f "$DOCKERFILE_PATH" .
}

function run_docker_container {
   echo "Stopping and removing existing container (if any)..."
   sudo docker stop "$CONTAINER_NAME" 2>/dev/null || true
   sudo docker rm "$CONTAINER_NAME" 2>/dev/null || true
    
    echo "Running Docker container..."
   sudo docker run -d --name "$CONTAINER_NAME" -p 8080:8080 "$IMAGE_NAME"
}

# Main Script Execution
pull_latest_code
build_docker_image
run_docker_container

echo "Deployment complete."
