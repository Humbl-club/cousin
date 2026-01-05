# S3 Email Forwarder

Enterprise-grade AWS Lambda function for forwarding emails from S3 to a target email address via Amazon SES. Built with Java 11, featuring parallel processing, comprehensive error handling, and production-ready observability.

## Features

- ✅ **Scalable Architecture**: AWS Lambda with automatic scaling
- ✅ **Parallel Processing**: Concurrent handling of multiple S3 events
- ✅ **Email Size Validation**: Enforces SES 10MB limit
- ✅ **Retry Logic**: Exponential backoff for SES rate limits
- ✅ **Comprehensive Error Handling**: Custom exceptions with context
- ✅ **CloudWatch Metrics**: EMF format for monitoring
- ✅ **Parameterized Logging**: Performance-optimized SLF4J
- ✅ **Input Validation**: RFC 5322 email validation
- ✅ **Resource Management**: Proper stream handling
- ✅ **Full Test Coverage**: Unit tests with Mockito

## Architecture

```
S3 Bucket → S3 Event → Lambda → Email Processing → SES → Target Email
                         ↓
                   CloudWatch Logs/Metrics
```

### Components

- **S3Fetcher**: Retrieves email objects from S3 with size validation
- **EmailForwarder**: Parses MIME messages and sends via SES
- **S3EventLambdaHandler**: Orchestrates parallel processing with error handling
- **Configuration**: Validates and manages environment variables

## Prerequisites

- Java 11 or higher
- Maven 3.6+
- AWS Account with:
  - S3 bucket for email storage
  - SES verified email addresses
  - Lambda execution role with appropriate permissions

## Building

```bash
# Install dependencies and run tests
mvn clean test

# Package Lambda deployment artifact
mvn clean package

# The deployable JAR will be at:
# target/s3-email-forwarder-1.0-SNAPSHOT.jar
```

## Configuration

### Environment Variables

| Variable | Required | Default | Description |
|----------|----------|---------|-------------|
| `TARGET_EMAIL` | Yes | - | Email address to forward emails to |
| `VERIFIED_SENDER_EMAIL` | No | TARGET_EMAIL | SES-verified sender address |
| `AWS_REGION` | No | Default region | AWS region for S3/SES clients |
| `MAX_EMAIL_SIZE_MB` | No | 10 | Maximum email size (1-10 MB) |
| `SES_MAX_RETRIES` | No | 3 | SES retry attempts (0-10) |

### AWS IAM Permissions

Lambda execution role needs:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "s3:GetObject"
      ],
      "Resource": "arn:aws:s3:::your-email-bucket/*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "ses:SendRawEmail"
      ],
      "Resource": "*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "logs:CreateLogGroup",
        "logs:CreateLogStream",
        "logs:PutLogEvents"
      ],
      "Resource": "arn:aws:logs:*:*:*"
    }
  ]
}
```

## Deployment

### Option 1: AWS Console

1. Build the JAR: `mvn clean package`
2. Go to AWS Lambda Console
3. Create new function:
   - Runtime: Java 11
   - Handler: `com.example.emailforwarder.handler.S3EventLambdaHandler::handleRequest`
   - Upload `target/s3-email-forwarder-1.0-SNAPSHOT.jar`
4. Configure environment variables
5. Set memory to 512MB+ (for large emails)
6. Set timeout to 60 seconds
7. Add S3 trigger with event type `s3:ObjectCreated:*`

### Option 2: AWS CLI

```bash
# Create Lambda function
aws lambda create-function \
  --function-name s3-email-forwarder \
  --runtime java11 \
  --role arn:aws:iam::YOUR_ACCOUNT:role/lambda-execution-role \
  --handler com.example.emailforwarder.handler.S3EventLambdaHandler::handleRequest \
  --zip-file fileb://target/s3-email-forwarder-1.0-SNAPSHOT.jar \
  --timeout 60 \
  --memory-size 512 \
  --environment Variables="{TARGET_EMAIL=recipient@example.com,VERIFIED_SENDER_EMAIL=sender@example.com,AWS_REGION=us-east-1}"

# Add S3 trigger
aws lambda add-permission \
  --function-name s3-email-forwarder \
  --statement-id s3-trigger \
  --action lambda:InvokeFunction \
  --principal s3.amazonaws.com \
  --source-arn arn:aws:s3:::your-email-bucket

aws s3api put-bucket-notification-configuration \
  --bucket your-email-bucket \
  --notification-configuration file://s3-notification.json
```

**s3-notification.json**:
```json
{
  "LambdaFunctionConfigurations": [
    {
      "LambdaFunctionArn": "arn:aws:lambda:us-east-1:YOUR_ACCOUNT:function:s3-email-forwarder",
      "Events": ["s3:ObjectCreated:*"],
      "Filter": {
        "Key": {
          "FilterRules": [
            {
              "Name": "prefix",
              "Value": "emails/"
            }
          ]
        }
      }
    }
  ]
}
```

### Option 3: Terraform

```hcl
resource "aws_lambda_function" "email_forwarder" {
  filename         = "target/s3-email-forwarder-1.0-SNAPSHOT.jar"
  function_name    = "s3-email-forwarder"
  role            = aws_iam_role.lambda_role.arn
  handler         = "com.example.emailforwarder.handler.S3EventLambdaHandler::handleRequest"
  runtime         = "java11"
  timeout         = 60
  memory_size     = 512

  environment {
    variables = {
      TARGET_EMAIL          = "recipient@example.com"
      VERIFIED_SENDER_EMAIL = "sender@example.com"
      AWS_REGION           = "us-east-1"
    }
  }
}

resource "aws_s3_bucket_notification" "email_bucket" {
  bucket = aws_s3_bucket.email_bucket.id

  lambda_function {
    lambda_function_arn = aws_lambda_function.email_forwarder.arn
    events              = ["s3:ObjectCreated:*"]
    filter_prefix       = "emails/"
  }
}
```

## Amazon SES Setup

### 1. Verify Email Addresses

```bash
# Verify sender email
aws ses verify-email-identity --email-address sender@example.com

# Verify recipient email (only needed in sandbox)
aws ses verify-email-identity --email-address recipient@example.com
```

### 2. Move Out of SES Sandbox (Production)

1. Go to AWS SES Console
2. Request production access
3. Explain your use case
4. Typical approval time: 24 hours

### 3. Configure S3 to Receive Emails

1. Create S3 bucket with appropriate permissions
2. Configure SES receipt rules:

```bash
aws ses create-receipt-rule \
  --rule-set-name default-rule-set \
  --rule '{
    "Name": "store-emails",
    "Enabled": true,
    "Recipients": ["yourdomain.com"],
    "Actions": [
      {
        "S3Action": {
          "BucketName": "your-email-bucket",
          "ObjectKeyPrefix": "emails/"
        }
      }
    ]
  }'
```

## Local Testing

### Command-Line Mode

```bash
# Set environment variables
export TARGET_EMAIL="recipient@example.com"
export VERIFIED_SENDER_EMAIL="sender@example.com"
export AWS_REGION="us-east-1"

# Run the JAR
java -jar target/s3-email-forwarder-1.0-SNAPSHOT.jar your-bucket email-key
```

### Unit Tests

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=S3FetcherTest

# Run with coverage
mvn test jacoco:report
```

## Monitoring

### CloudWatch Logs

Logs include structured information:
```
INFO  Processing S3 Event for Bucket: my-bucket, Key: emails/123.eml
INFO  Email forwarded successfully. MessageId: abc123, Duration: 234ms
INFO  MONITORING|EmailForwarded|Count=1|Size=5120|Duration=234|MessageId=abc123
```

### CloudWatch Metrics

Custom metrics in EMF format:
- `EmailForwarded`: Successful forwards (count, size, duration)
- `BatchProcessed`: Batch processing (total, success, failures)

### CloudWatch Alarms

Example alarm for failures:

```bash
aws cloudwatch put-metric-alarm \
  --alarm-name email-forward-failures \
  --alarm-description "Alert on email forwarding failures" \
  --metric-name Errors \
  --namespace AWS/Lambda \
  --statistic Sum \
  --period 300 \
  --threshold 5 \
  --comparison-operator GreaterThanThreshold \
  --dimensions Name=FunctionName,Value=s3-email-forwarder
```

## Production Considerations

### Dead Letter Queue (DLQ)

Configure a DLQ for failed invocations:

```bash
aws lambda update-function-configuration \
  --function-name s3-email-forwarder \
  --dead-letter-config TargetArn=arn:aws:sqs:us-east-1:ACCOUNT:email-forwarder-dlq
```

### Provisioned Concurrency

For latency-sensitive use cases:

```bash
aws lambda put-provisioned-concurrency-config \
  --function-name s3-email-forwarder \
  --provisioned-concurrent-executions 5
```

### SES Rate Limits

Default SES sending rate: **14 emails/second**

Request increase for high volume:
1. AWS Console → SES → Account Dashboard
2. Request sending limit increase
3. Document your use case

### Memory and Timeout

Recommendations based on email size:
- **Small emails (<1MB)**: 512MB memory, 30s timeout
- **Medium emails (1-5MB)**: 1024MB memory, 45s timeout
- **Large emails (5-10MB)**: 1536MB memory, 60s timeout

## Troubleshooting

### Common Issues

**Issue**: `Email exceeds maximum size limit`
- **Solution**: Increase `MAX_EMAIL_SIZE_MB` or check source email size

**Issue**: `Email address is not verified`
- **Solution**: Verify sender/recipient in SES Console or move out of sandbox

**Issue**: `Access Denied` fetching from S3
- **Solution**: Check Lambda execution role has `s3:GetObject` permission

**Issue**: `Rate exceeded` from SES
- **Solution**: Request SES sending rate increase or implement additional backoff

**Issue**: Lambda timeout
- **Solution**: Increase timeout configuration or Lambda memory

### Debug Logging

Enable debug logs:

```bash
aws lambda update-function-configuration \
  --function-name s3-email-forwarder \
  --environment Variables="{TARGET_EMAIL=test@example.com,LOG_LEVEL=DEBUG}"
```

## Performance

### Benchmarks

- **Cold Start**: ~2-3 seconds (Java 11 Lambda)
- **Warm Execution**: ~200-500ms per email
- **Parallel Processing**: 10 concurrent emails/invocation
- **Throughput**: Limited by SES rate (default 14/sec)

### Optimization Tips

1. **Use provisioned concurrency** to eliminate cold starts
2. **Batch S3 events** to process multiple emails per invocation
3. **Request SES rate increase** for high-volume scenarios
4. **Monitor CloudWatch metrics** to identify bottlenecks

## Security

- **No secrets in code**: All configuration via environment variables
- **Email validation**: RFC 5322 pattern matching
- **Size limits**: Prevents memory exhaustion
- **Least privilege IAM**: Minimal required permissions
- **Encrypted at rest**: S3 and SES encryption supported

## Contributing

1. Fork the repository
2. Create feature branch: `git checkout -b feature/my-feature`
3. Write tests for new functionality
4. Ensure all tests pass: `mvn test`
5. Submit pull request

## License

This project is licensed under the MIT License.

## Support

For issues and questions:
- Open GitHub issue
- Check CloudWatch Logs for error details
- Review AWS Lambda/SES documentation

## Version History

### 1.0.0 (Current)
- Initial release
- S3 event processing
- SES email forwarding
- Parallel processing
- Comprehensive error handling
- CloudWatch metrics
- Full test coverage
