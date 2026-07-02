$ErrorActionPreference = "Stop"

# Helper function to assert values
function Assert-Equals($actual, $expected, $message) {
    if ($actual -eq $expected) {
        Write-Host "[PASS] $message" -ForegroundColor Green
    } else {
        Write-Error "[FAIL] $message (Expected: '$expected', Actual: '$actual')"
    }
}

# Helper function to assert not null
function Assert-NotNull($value, $message) {
    if ($null -ne $value) {
        Write-Host "[PASS] $message" -ForegroundColor Green
    } else {
        Write-Error "[FAIL] $message (Value is null)"
    }
}

# Wait for server to boot
Write-Host "Waiting for Spring Boot server to become responsive on http://localhost:8080..."
$serverUp = $false
for ($i = 1; $i -le 20; $i++) {
    try {
        $response = Invoke-RestMethod -Uri "http://localhost:8080/api/claims" -Method Get -TimeoutSec 2
        $serverUp = $true
        Write-Host "Server is up and responsive!" -ForegroundColor Green
        break
    } catch {
        Write-Host "Attempt $i - Server not ready yet, sleeping 2s..."
        Start-Sleep -Seconds 2
    }
}

if (-not $serverUp) {
    Write-Error "Server failed to start within the timeout period."
}

# Define URL endpoints
$budgetsUrl = "http://localhost:8080/api/budgets"
$claimsUrl = "http://localhost:8080/api/claims"

# Generate a random department name for idempotency
$deptName = "Marketing_" + (Get-Random)

Write-Host "`n--- E2E Tests Starting (Department: $deptName) ---"

# 2. Create budget (FR-3)
Write-Host "`nTest Case 1: Create a monthly budget for $deptName"
$budgetBody = @{
    department = $deptName
    month = 6
    year = 2026
    budgetAmount = 5000.00
} | ConvertTo-Json

$budgetRes = Invoke-RestMethod -Uri $budgetsUrl -Method Post -Body $budgetBody -ContentType "application/json"
Assert-NotNull $budgetRes.id "Budget ID is assigned"
Assert-Equals $budgetRes.department $deptName "Budget department matches"
Assert-Equals $budgetRes.month 6 "Budget month matches"
Assert-Equals $budgetRes.year 2026 "Budget year matches"
Assert-Equals $budgetRes.budgetAmount 5000.00 "Budget amount is 5000.00"

# 3. Prevent duplicate budget creation (FR-3 validation)
Write-Host "`nTest Case 2: Create duplicate budget (Should fail with 409)"
try {
    Invoke-RestMethod -Uri $budgetsUrl -Method Post -Body $budgetBody -ContentType "application/json"
    Write-Error "[FAIL] Duplicate budget creation succeeded when it should have failed!"
} catch {
    $statusCode = $_.Exception.Response.StatusCode.value__
    Assert-Equals $statusCode 409 "Duplicate budget returns 409 Conflict status"
}

# 4. Submit an expense claim (FR-1)
Write-Host "`nTest Case 3: Submit a valid expense claim"
$claimBody1 = @{
    employeeName = "John Doe"
    department = $deptName
    expenseCategory = "Advertising"
    amount = 2000.00
    expenseDate = "2026-06-15"
    description = "Google Ads campaign"
} | ConvertTo-Json

$claimRes1 = Invoke-RestMethod -Uri $claimsUrl -Method Post -Body $claimBody1 -ContentType "application/json"
Assert-NotNull $claimRes1.id "Claim ID is assigned"
Assert-Equals $claimRes1.employeeName "John Doe" "Employee name matches"
Assert-Equals $claimRes1.status "PENDING" "Claim status defaults to PENDING on creation"
$claim1Id = $claimRes1.id

# 5. Review claim: Approve within budget (FR-2, FR-4)
Write-Host "`nTest Case 4: Approve expense claim within budget"
$approveBody = @{
    reviewRemark = "Approved Google Ads expense"
} | ConvertTo-Json

$approvedRes1 = Invoke-RestMethod -Uri "$claimsUrl/$claim1Id/approve" -Method Put -Body $approveBody -ContentType "application/json"
Assert-Equals $approvedRes1.status "APPROVED" "Claim status transitioned to APPROVED"
Assert-Equals $approvedRes1.reviewRemark "Approved Google Ads expense" "Review remark is recorded"

# 6. Submit a second expense claim (FR-1)
Write-Host "`nTest Case 5: Submit a second expense claim"
$claimBody2 = @{
    employeeName = "Jane Smith"
    department = $deptName
    expenseCategory = "Event"
    amount = 3500.00 # 3500 + 2000 = 5500, which exceeds 5000 budget
    expenseDate = "2026-06-20"
    description = "Catering services"
} | ConvertTo-Json

$claimRes2 = Invoke-RestMethod -Uri $claimsUrl -Method Post -Body $claimBody2 -ContentType "application/json"
Assert-Equals $claimRes2.status "PENDING" "Second claim status is PENDING"
$claim2Id = $claimRes2.id

# 7. Approve second claim: Should exceed budget and be rejected (FR-4)
Write-Host "`nTest Case 6: Approve second claim (Should fail with 400 - Budget Exceeded)"
try {
    Invoke-RestMethod -Uri "$claimsUrl/$claim2Id/approve" -Method Put -Body $approveBody -ContentType "application/json"
    Write-Error "[FAIL] Claim approved successfully, but it should have failed due to budget limits!"
} catch {
    $statusCode = $_.Exception.Response.StatusCode.value__
    Assert-Equals $statusCode 400 "Exceeding budget returns 400 Bad Request status"
    
    # Read the error content to check message
    $streamReader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
    $errorJson = $streamReader.ReadToEnd() | ConvertFrom-Json
    Assert-NotNull $errorJson.message "Error response message exists"
    Write-Host "Error Response Message: $($errorJson.message)" -ForegroundColor Cyan
}

# 8. Reject the second claim (FR-2)
Write-Host "`nTest Case 7: Reject the second claim"
$rejectBody = @{
    reviewRemark = "Budget exceeded for this month, rejected"
} | ConvertTo-Json

$rejectedRes2 = Invoke-RestMethod -Uri "$claimsUrl/$claim2Id/reject" -Method Put -Body $rejectBody -ContentType "application/json"
Assert-Equals $rejectedRes2.status "REJECTED" "Claim status transitioned to REJECTED"
Assert-Equals $rejectedRes2.reviewRemark "Budget exceeded for this month, rejected" "Review remark is recorded"

# 9. Verify state transition finality (FR-2)
Write-Host "`nTest Case 8: Try to approve a rejected claim (Should fail with 409)"
try {
    Invoke-RestMethod -Uri "$claimsUrl/$claim2Id/approve" -Method Put -Body $approveBody -ContentType "application/json"
    Write-Error "[FAIL] Allowed status transition on a final claim!"
} catch {
    $statusCode = $_.Exception.Response.StatusCode.value__
    Assert-Equals $statusCode 409 "State transition conflict returns 409 Conflict status"
}

# 10. Fetch monthly summary (FR-6)
Write-Host "`nTest Case 9: Retrieve Monthly Finance Summary"
$summary = Invoke-RestMethod -Uri "$claimsUrl/summary?department=$deptName&month=6&year=2026" -Method Get
Assert-Equals $summary.department $deptName "Summary department matches"
Assert-Equals $summary.budgetAmount 5000.00 "Summary budget amount matches"
Assert-Equals $summary.budgetExists $true "Summary budgetExists is true"
Assert-Equals $summary.totalApprovedAmount 2000.00 "Summary totalApprovedAmount matches (2000.00)"
Assert-Equals $summary.totalPendingAmount 0.00 "Summary totalPendingAmount matches (0.00)"
Assert-Equals $summary.remainingBudget 3000.00 "Summary remainingBudget matches (5000 - 2000 = 3000)"
Assert-Equals $summary.pendingCount 0 "Summary pendingCount is 0"
Assert-Equals $summary.approvedCount 1 "Summary approvedCount is 1"
Assert-Equals $summary.rejectedCount 1 "Summary rejectedCount is 1"

# 11. Fetch claims with dynamic filters (FR-5)
Write-Host "`nTest Case 10: List claims with combination filter ($deptName department + APPROVED status)"
$filteredClaims = Invoke-RestMethod -Uri "${claimsUrl}?department=${deptName}&status=APPROVED" -Method Get
Assert-Equals $filteredClaims.Length 1 "Filtered claims list size is 1"
Assert-Equals $filteredClaims[0].employeeName "John Doe" "First claim belongs to John Doe"

Write-Host "`n--- E2E Tests Completed Successfully ---" -ForegroundColor Green
