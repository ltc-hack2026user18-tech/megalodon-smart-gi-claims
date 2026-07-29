type Audience = 'customer' | 'operations'

const CUSTOMER_LABELS: Record<string, string> = {
  ACTIVE: 'Cover active',
  CLAIM_AUTHORIZED: 'Claim approved',
  CLAIM_DENIED: 'Claim not approved',
  MANUAL_REVIEW_REQUIRED: 'Review needed',
  REVIEW_APPROVED: 'Review approved',
  REVIEW_DENIED: 'Review not approved',
  PAYOUT_INITIATED: 'Payout being processed',
  PAYOUT_FAILED: 'Payout delayed',
  CLAIM_SETTLED: 'Payout completed',
  CLAIM_IN_PROGRESS: 'Claim in progress',
  THRESHOLD_MET: 'Rainfall trigger met',
  THRESHOLD_NOT_MET: 'Rainfall below trigger',
  OUTSIDE_COVER_WINDOW: 'Outside cover period',
  REVIEW_APPROVAL_RECORDED: 'First review completed',
  REVIEWER_ALREADY_VOTED: 'This reviewer has already voted',
  PREPARED: 'Updating your policy record',
  SUBMITTED: 'Updating your policy record',
  FINALIZED: 'Complete',
  REJECTED: 'Not completed',
  UNKNOWN: 'Status unknown',
  SUCCEEDED: 'Succeeded',
  FAILED: 'Failed',
}

const OPERATIONS_LABELS: Record<string, string> = {
  ACTIVE: 'Policy active',
  CLAIM_AUTHORIZED: 'Claim authorized by policy rule',
  CLAIM_DENIED: 'Claim denied',
  MANUAL_REVIEW_REQUIRED: 'Manual review required',
  REVIEW_APPROVED: 'Maker-checker approval complete',
  REVIEW_DENIED: 'Review denied',
  PAYOUT_INITIATED: 'Payout initiated',
  PAYOUT_FAILED: 'Provider payout failed',
  CLAIM_SETTLED: 'Claim settled',
  CLAIM_IN_PROGRESS: 'Claim in progress',
  THRESHOLD_MET: 'Threshold met',
  THRESHOLD_NOT_MET: 'Threshold not met',
  OUTSIDE_COVER_WINDOW: 'Outside cover window',
  REVIEW_APPROVAL_RECORDED: 'First reviewer approval recorded',
  REVIEWER_ALREADY_VOTED: 'Reviewer already voted',
  PREPARED: 'Ledger operation pending',
  SUBMITTED: 'Ledger operation pending',
  FINALIZED: 'Finalized',
  REJECTED: 'Rejected',
  UNKNOWN: 'Unknown',
  SUCCEEDED: 'Succeeded',
  FAILED: 'Failed',
}

export function statusLabel(
  code: string | null | undefined,
  audience: Audience,
): string {
  if (!code) {
    return audience === 'customer' ? 'Status unavailable' : 'No status'
  }
  const map = audience === 'customer' ? CUSTOMER_LABELS : OPERATIONS_LABELS
  return map[code] ?? code.replaceAll('_', ' ').toLowerCase()
}

export function statusTone(
  code: string | null | undefined,
): 'success' | 'warning' | 'critical' | 'information' | 'neutral' {
  if (!code) return 'neutral'
  if (
    ['ACTIVE', 'CLAIM_AUTHORIZED', 'REVIEW_APPROVED', 'CLAIM_SETTLED', 'FINALIZED', 'SUCCEEDED', 'THRESHOLD_MET'].includes(
      code,
    )
  ) {
    return 'success'
  }
  if (
    ['MANUAL_REVIEW_REQUIRED', 'PAYOUT_INITIATED', 'PREPARED', 'SUBMITTED', 'UNKNOWN', 'CLAIM_IN_PROGRESS', 'REVIEW_APPROVAL_RECORDED'].includes(
      code,
    )
  ) {
    return 'information'
  }
  if (['PAYOUT_FAILED', 'THRESHOLD_NOT_MET', 'OUTSIDE_COVER_WINDOW'].includes(code)) {
    return 'warning'
  }
  if (
    ['CLAIM_DENIED', 'REVIEW_DENIED', 'REJECTED', 'FAILED', 'REVIEWER_ALREADY_VOTED'].includes(
      code,
    )
  ) {
    return 'critical'
  }
  return 'neutral'
}
