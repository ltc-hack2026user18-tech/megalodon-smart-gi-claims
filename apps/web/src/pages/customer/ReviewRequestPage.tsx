import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import {
  clearIdempotencyIntent,
  idempotencyKeyForIntent,
} from '../../api/idempotency'
import { getPolicyState, getPolicyTimeline, requestReview } from '../../api/services'
import type { PolicyState, PolicyTimeline } from '../../api/types'
import { statusLabel } from '../../content/status-labels'
import { Button } from '../../components/Button'
import { DefinitionList, LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { usePageTitle } from '../../hooks/usePageTitle'

export function ReviewRequestPage() {
  const { policyId = '' } = useParams()
  const navigate = useNavigate()
  const [state, setState] = useState<PolicyState | null>(null)
  const [timeline, setTimeline] = useState<PolicyTimeline | null>(null)
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [success, setSuccess] = useState(false)
  usePageTitle('Request a review')

  useEffect(() => {
    async function load() {
      try {
        const [policyState, policyTimeline] = await Promise.all([
          getPolicyState(policyId),
          getPolicyTimeline(policyId),
        ])
        setState(policyState)
        setTimeline(policyTimeline)
      } catch (caught) {
        setError(
          caught instanceof ApiClientError
            ? caught.ui.message
            : 'Unable to load review details.',
        )
      } finally {
        setLoading(false)
      }
    }
    void load()
  }, [policyId])

  const eligible =
    state?.claimStatus === 'CLAIM_DENIED' || state?.reasonCode === 'THRESHOLD_NOT_MET'

  async function onSubmit() {
    setSubmitting(true)
    setError(null)
    try {
      const reasonHash = 'sha256:customer-review-request'
      const intent = `request-review:${policyId}`
      await requestReview(
        policyId,
        reasonHash,
        idempotencyKeyForIntent(intent, { policyId, reasonHash }),
      )
      clearIdempotencyIntent(intent)
      setSuccess(true)
    } catch (caught) {
      setError(
        caught instanceof ApiClientError
          ? caught.ui.message
          : 'Review request could not be submitted.',
      )
    } finally {
      setSubmitting(false)
    }
  }

  if (loading) return <LoadingRegion label="Loading review details" />

  return (
    <div className="page page--narrow page--transaction">
      <p className="section-eyebrow">Claim recovery</p>
      <PageHeader
        title="Request a review"
        description="Ask two authorized reviewers to check whether the original decision should stand."
      />
      {!eligible ? (
        <p className="status-message status-message--warning" role="status">
          This policy is not eligible for review right now.
        </p>
      ) : null}
      {timeline?.entries.some((entry) => entry.action === 'SUBMIT_OBSERVATION') ? (
        <section className="outcome-panel">
          <p className="section-eyebrow">Original weather decision</p>
          <h2>{statusLabel(state?.reasonCode, 'customer')}</h2>
          <p>The recorded observation remains unchanged while the decision is reviewed.</p>
        </section>
      ) : null}
      <DefinitionList
        className="summary-grid review-explainer"
        items={[
          {
            term: 'Original reason',
            detail: statusLabel(state?.reasonCode, 'customer'),
          },
          {
            term: 'What review can do',
            detail: 'Ask trained reviewers to confirm whether the denial should stand.',
          },
          {
            term: 'What review cannot do',
            detail: 'Change the recorded weather observation or guarantee a payout.',
          },
        ]}
      />
      {success ? (
        <p className="status-message status-message--success" role="status">
          Review requested. We will update your policy when a decision is recorded.
        </p>
      ) : (
        <Button
          disabled={!eligible}
          pending={submitting}
          pendingLabel="Requesting…"
          onClick={onSubmit}
        >
          Request a review
        </Button>
      )}
      {error ? (
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      ) : null}
      <Button variant="secondary" onClick={() => navigate(`/customer/policies/${policyId}`)}>
        Back to policy
      </Button>
    </div>
  )
}
