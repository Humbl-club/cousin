# Quick Start Guide

## 🚀 Build & Deploy in 5 Minutes

### 1. Build
```bash
mvn clean package
```
Output: `target/s3-email-forwarder-1.0-SNAPSHOT.jar`

### 2. Configure Environment Variables
```bash
export TARGET_EMAIL="recipient@example.com"
export VERIFIED_SENDER_EMAIL="sender@example.com"
export AWS_REGION="us-east-1"
```

### 3. Deploy to Lambda
```bash
aws lambda create-function \
  --function-name s3-email-forwarder \
  --runtime java11 \
  --role arn:aws:iam::YOUR_ACCOUNT:role/lambda-execution-role \
  --handler com.example.emailforwarder.handler.S3EventLambdaHandler::handleRequest \
  --zip-file fileb://target/s3-email-forwarder-1.0-SNAPSHOT.jar \
  --timeout 60 \
  --memory-size 512 \
  --environment Variables="{TARGET_EMAIL=recipient@example.com,VERIFIED_SENDER_EMAIL=sender@example.com,AWS_REGION=us-east-1}"
```

### 4. Verify SES Email
```bash
aws ses verify-email-identity --email-address sender@example.com
aws ses verify-email-identity --email-address recipient@example.com
```

### 5. Add S3 Trigger
```bash
aws s3api put-bucket-notification-configuration \
  --bucket your-email-bucket \
  --notification-configuration '{
    "LambdaFunctionConfigurations": [{
      "LambdaFunctionArn": "arn:aws:lambda:us-east-1:ACCOUNT:function:s3-email-forwarder",
      "Events": ["s3:ObjectCreated:*"]
    }]
  }'
```

## ✅ Done!

Upload an email to S3 and watch it get forwarded!

---

## 🧪 Local Testing

```bash
# Set environment
export TARGET_EMAIL="test@example.com"
export VERIFIED_SENDER_EMAIL="sender@example.com"
export AWS_REGION="us-east-1"

# Run locally
java -jar target/s3-email-forwarder-1.0-SNAPSHOT.jar my-bucket email-key

# Run tests
mvn test
```

---

## 📊 Monitor

### CloudWatch Logs
```bash
aws logs tail /aws/lambda/s3-email-forwarder --follow
```

### CloudWatch Metrics
- Go to AWS Console → CloudWatch → Metrics
- Look for custom namespace with email forwarding metrics

---

## 🔧 Common Configuration

### Small Emails (<1MB)
```
Memory: 512MB
Timeout: 30s
```

### Large Emails (5-10MB)
```
Memory: 1536MB
Timeout: 60s
```

### High Volume
```
SES_MAX_RETRIES: 5
Enable provisioned concurrency
Request SES rate increase
```

---

## ⚠️ Troubleshooting

| Error | Solution |
|-------|----------|
| "Email address not verified" | Verify in SES Console |
| "Access Denied" | Check Lambda IAM role |
| "Email too large" | Increase MAX_EMAIL_SIZE_MB |
| "Rate exceeded" | Request SES limit increase |
| Timeout | Increase Lambda timeout/memory |

---

## 📚 Full Documentation

See [README.md](README.md) for complete documentation.
