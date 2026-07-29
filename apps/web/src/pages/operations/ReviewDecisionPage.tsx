import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import {
  clearIdempotencyIntent,
  idempotencyKeyForIntent,
} from '../../api/idempotency'
import { getPolicyState, getPolicyTimeline, submitReviewDecision } from '../../api/services'
import type { PolicyState, PolicyTimeline } from '../../api/types'
import { statusLabel } from '../../content/status-labels'
import { useActor } from '../../auth/actor-context'
import { Button } from '../../components/Button'
import { DefinitionList, LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { usePageTitle } from '../../hooks/usePageTitle'

export function ReviewDecisionPage() {
  const { reviewId = '' } = useParams()
  const [searchParams] = useSearchParams()
  const policyId = searchParams.get('policyId') ?? ''
  const { persona } = useActor()
  const [state, setState] = useState<PolicyState | null>(null)
  const [timeline, setTimeline] = useState<PolicyTimeline | null>(null)
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [messageTone, setMessageTone] = useState<'success' | 'information' | 'critical'>('information')
  const [error, setError] = useState<string | null>(null)
  usePageTitle('Review decision')

  useEffect(() => {
    if (!policyId) {
      setLoading(false)
      return
    }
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
            : 'Review details could not be loaded.',
        )
      } finally {
        setLoading(false)
      }
    }
    void load()
  }, [policyId])

  async function vote(approved: boolean) {
    if (!policyId) return
    setSubmitting(true)
    setError(null)
    setMessage(null)
    try {
      const body = {
        approved,
        reasonHash: `sha256:${persona.id}-${approved ? 'approve' : 'deny'}`,
      }
      const intent = `review-vote:${policyId}:${reviewId}:${persona.id}`
      const result = await submitReviewDecision(
        policyId,
        reviewId,
        body,
        idempotencyKeyForIntent(intent, body),
      )
      clearIdempotencyIntent(intent)
      setMessage(
        `${statusLabel(result.operationState, 'operations')}: ${statusLabel(
          result.reasonCode,
          'operations',
        )}`,
      )
      setMessageTone(
        result.operationState === 'REJECTED'
          ? 'critical'
          : result.reasonCode === 'REVIEW_APPROVED'
            ? 'success'
            : 'information',
      )
      const refreshed = await getPolicyState(policyId)
      setState(refreshed)
    } catch (caught) {
      setError(
        caught instanceof ApiClientError
          ? caught.ui.message
          : 'Review vote could not be recorded.',
      )
    } finally {
      setSubmitting(false)
    }
  }

  if (!policyId) {
    return (
      <div className="page page--narrow">
        <PageHeader
          title="Review unavailable"
          description="Open this page from a policy work item with a policy reference."
        />
      </div>
    )
  }

  if (loading) return <LoadingRegion label="Loading review" />

  const reviewComplete =
    state?.reasonCode === 'REVIEW_APPROVED' ||
    state?.reasonCode === 'REVIEW_DENIED'

  return (
    <div className="page page--narrow page--transaction page--review-decision">
      <p className="section-eyebrow">Maker-checker review</p>
      <PageHeader
        title="Review decision"
        description={`Review ${reviewId.slice(0, 8).toUpperCase()} · Acting as ${persona.label}`}
      />
      <DefinitionList
        className="summary-grid review-summary"
        items={[
          {
            term: 'Policy reference',
            detail: policyId.slice(0, 8).toUpperCase(),
          },
          {
            term: 'Current claim status',
            detail: statusLabel(state?.claimStatus ?? state?.reasonCode, 'operations'),
          },
          {
            term: 'Original reason',
            detail: statusLabel(state?.reasonCode, 'operations'),
          },
        ]}
      />
      {timeline?.entries.some((entry) => entry.action === 'SUBMIT_OBSERVATION') ? (
        <section className="outcome-panel">
          <p className="section-eyebrow">Governed weather outcome</p>
          <h2>{statusLabel(state?.reasonCode, 'operations')}</h2>
          <p>Review the policy outcome and prior votes. The recorded observation cannot be edited here.</p>
        </section>
      ) : null}
      <p>
        Maker must approve first. A second vote from the same reviewer is rejected. Checker
        approval completes maker-checker review.
      </p>
      <div className="action-row">
        <Button disabled={reviewComplete} pending={submitting} onClick={() => vote(true)}>
          Approve review
        </Button>
        <Button
          variant="secondary"
          disabled={reviewComplete}
          pending={submitting}
          onClick={() => vote(false)}
        >
          Deny review
        </Button>
      </div>
      {message ? (
        <p
          className={`status-message status-message--${messageTone}`}
          role={messageTone === 'critical' ? 'alert' : 'status'}
        >
          {message}
        </p>
      ) : null}
      {error ? (
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      ) : null}
      <Link className="text-link" to={`/operations/policies/${policyId}`}>
        Back to policy operations
      </Link>
    </div>
  )
}
