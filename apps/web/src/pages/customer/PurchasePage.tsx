import { useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import {
  clearIdempotencyIntent,
  idempotencyKeyForIntent,
  stableSessionId,
} from '../../api/idempotency'
import { pollWithBackoff } from '../../api/polling'
import {
  getOnboarding,
  getPolicyholderName,
  getQuote,
  savePolicyCoverWindow,
  savePolicyholderName,
} from '../../api/session-store'
import { getPolicyState, purchasePolicy } from '../../api/services'
import {
  formatDateRange,
  formatMinorUnits,
  locationLabel,
  triggerPhrase,
} from '../../content/format'
import { Button } from '../../components/Button'
import { DefinitionList, LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { StatusPill } from '../../components/StatusPill'
import { usePageTitle } from '../../hooks/usePageTitle'

export function PurchasePage() {
  const { onboardingId = '' } = useParams()
  const navigate = useNavigate()
  const onboarding = useMemo(() => getOnboarding(onboardingId), [onboardingId])
  const quote = useMemo(
    () => (onboarding ? getQuote(onboarding.quoteId) : null),
    [onboarding],
  )
  const policyholderName = useMemo(
    () => (onboarding ? getPolicyholderName(onboarding.quoteId) : null),
    [onboarding],
  )
  usePageTitle('Buy cover')
  const [submitting, setSubmitting] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [issuedPolicyId, setIssuedPolicyId] = useState<string | null>(null)

  if (!onboarding || !quote) {
    return (
      <div className="page page--narrow">
        <PageHeader
          title="Purchase unavailable"
          description="Complete onboarding from your quote to continue."
        />
        <Button onClick={() => navigate('/customer/quote')}>Get cover</Button>
      </div>
    )
  }

  async function buyCover() {
    if (!onboarding || !quote) return
    setSubmitting(true)
    setError(null)
    setStatus('Issuing your policy…')
    const policyId = stableSessionId(`purchase-policy:${onboarding.onboardingId}`)
    try {
      const body = {
        onboardingId: onboarding.onboardingId,
        policyId,
      }
      const intent = `purchase:${onboarding.onboardingId}`
      const issuance = await purchasePolicy(
        body,
        idempotencyKeyForIntent(intent, body),
      )
      setIssuedPolicyId(issuance.policyId)
      if (policyholderName) savePolicyholderName(issuance.policyId, policyholderName)
      savePolicyCoverWindow(issuance.policyId, {
        startsAt: quote.coverStartsAt,
        endsAt: quote.coverEndsAt,
      })
      if (issuance.state === 'FINALIZED') {
        clearIdempotencyIntent(intent)
        navigate(`/customer/policies/${issuance.policyId}`)
        return
      }
      setStatus('Waiting for your policy record to finalize…')
      const result = await pollWithBackoff({
        fetch: () => getPolicyState(issuance.policyId),
        isDone: (state) => state.policyStatus === 'ACTIVE',
      })
      if (result.status === 'completed') {
        clearIdempotencyIntent(intent)
        navigate(`/customer/policies/${issuance.policyId}`)
      } else {
        setStatus('Policy issuance is still pending. You can check your policies shortly.')
      }
    } catch (caught) {
      if (caught instanceof ApiClientError) {
        setError(caught.ui.message)
      } else {
        setError('Purchase could not be completed.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="page page--narrow page--transaction">
      <p className="section-eyebrow">Final check</p>
      <PageHeader
        title="Confirm and buy cover"
        description="These terms come from your quote and cannot be changed during purchase."
      />
      <DefinitionList
        className="summary-grid summary-grid--purchase"
        items={[
          ...(policyholderName ? [{ term: 'Policyholder', detail: policyholderName }] : []),
          { term: 'Product', detail: quote.productDisplayName },
          { term: 'Rule version', detail: quote.ruleVersion },
          {
            term: 'Premium',
            detail: `${formatMinorUnits(quote.totalPremiumMinorUnits)} \u2014 charged on purchase`,
          },
          { term: 'Benefit', detail: formatMinorUnits(quote.benefitMinorUnits) },
          {
            term: 'Cover dates',
            detail: formatDateRange(quote.coverStartsAt, quote.coverEndsAt),
          },
          { term: 'Location', detail: locationLabel(quote.locationBucket) },
          {
            term: 'Rainfall trigger',
            detail: triggerPhrase(quote.triggerThreshold, quote.triggerUnit),
          },
          { term: 'Payout method', detail: 'Masked instrument on file' },
          { term: 'Consent', detail: `Accepted (${onboarding.consentVersion})` },
        ]}
      />
      {status ? (
        <p className="status-message status-message--information" role="status" aria-live="polite">
          {status}
        </p>
      ) : null}
      {error ? (
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      ) : null}
      {issuedPolicyId ? (
        <div className="stack">
          <StatusPill code="ACTIVE" />
          <Button onClick={() => navigate('/customer/policies')}>
            Check your policies
          </Button>
        </div>
      ) : (
        <Button pending={submitting} pendingLabel="Buying cover…" onClick={buyCover}>
          Buy cover
        </Button>
      )}
      {submitting ? <LoadingRegion label="Issuing policy" /> : null}
    </div>
  )
}
