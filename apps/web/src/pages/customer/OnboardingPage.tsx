import { useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import {
  clearIdempotencyIntent,
  idempotencyKeyForIntent,
} from '../../api/idempotency'
import { getPolicyholderName, getQuote, saveOnboarding } from '../../api/session-store'
import { CONSENT_VERSION, completeOnboarding } from '../../api/services'
import { formatMinorUnits, locationLabel } from '../../content/format'
import { Button } from '../../components/Button'
import { DefinitionList, LoadingRegion } from '../../components/ContentBlocks'
import { ErrorSummary } from '../../components/ErrorSummary'
import { PageHeader } from '../../components/PageHeader'
import { usePageTitle } from '../../hooks/usePageTitle'

const STEPS = [
  'Identity check & consent',
  'Payout method selection',
] as const

export function OnboardingPage() {
  const { quoteId = '' } = useParams()
  const navigate = useNavigate()
  const quote = useMemo(() => getQuote(quoteId), [quoteId])
  const policyholderName = useMemo(() => getPolicyholderName(quoteId), [quoteId])
  usePageTitle('Confirm your details')
  const [step, setStep] = useState(0)
  const [consentChecked, setConsentChecked] = useState(false)
  const [dataProcessingChecked, setDataProcessingChecked] = useState(false)
  const [payoutMethod, setPayoutMethod] = useState('masked-upi')
  const [submitting, setSubmitting] = useState(false)
  const [errors, setErrors] = useState<string[]>([])
  const [apiError, setApiError] = useState<string | null>(null)

  if (!quote) {
    return (
      <div className="page page--narrow">
        <PageHeader
          title="Quote unavailable"
          description="Return to quoting to continue."
        />
        <Button onClick={() => navigate('/customer/quote')}>Get cover</Button>
      </div>
    )
  }

  function continueFromConsent() {
    const nextErrors: string[] = []
    if (!consentChecked) nextErrors.push('Confirm consent before continuing')
    if (!dataProcessingChecked) nextErrors.push('Confirm data processing and identity before continuing')
    setErrors(nextErrors)
    if (nextErrors.length > 0) return
    setStep(1)
  }

  async function finishOnboarding() {
    if (!quote) return
    setApiError(null)
    const nextErrors: string[] = []
    if (!consentChecked) nextErrors.push('Confirm consent before continuing')
    if (!dataProcessingChecked) nextErrors.push('Confirm data processing and identity before continuing')
    setErrors(nextErrors)
    if (nextErrors.length > 0) return
    setSubmitting(true)
    try {
      const body = {
        quoteId: quote.quoteId,
        consentVersion: CONSENT_VERSION,
        consentHash: 'sha256:synthetic-consent',
        payoutInstrumentTokenHash: `sha256:synthetic-${payoutMethod}`,
      }
      const intent = `onboarding:${quote.quoteId}`
      const onboarding = await completeOnboarding(
        body,
        idempotencyKeyForIntent(intent, body),
      )
      clearIdempotencyIntent(intent)
      saveOnboarding(onboarding)
      navigate(`/customer/purchase/${onboarding.onboardingId}`)
    } catch (error) {
      if (error instanceof ApiClientError) {
        setApiError(error.ui.message)
      } else {
        setApiError('Onboarding could not be completed.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="page page--narrow page--transaction">
      <p className="section-eyebrow">Step {step + 1} of {STEPS.length}</p>
      <PageHeader
        title="Confirm your details"
        description="Synthetic checks only. No real identity or payment details are collected."
      />
      <ol className="step-list" aria-label="Onboarding progress">
        {STEPS.map((label, index) => {
          const className =
            index <= step ? 'step-list__item step-list__item--active' : 'step-list__item'
          if (index < step) {
            return (
              <li key={label} className={className}>
                <button type="button" className="step-list__button" onClick={() => setStep(index)}>
                  {label}
                </button>
              </li>
            )
          }
          return (
            <li key={label} className={className} aria-current={index === step ? 'step' : undefined}>
              {label}
            </li>
          )
        })}
      </ol>
      <DefinitionList
        className="summary-grid summary-grid--compact"
        items={[
          ...(policyholderName ? [{ term: 'Policyholder', detail: policyholderName }] : []),
          { term: 'Premium', detail: formatMinorUnits(quote.totalPremiumMinorUnits) },
          { term: 'Benefit', detail: formatMinorUnits(quote.benefitMinorUnits) },
          { term: 'Location', detail: locationLabel(quote.locationBucket) },
        ]}
      />
      <ErrorSummary errors={errors} />
      {apiError ? (
        <p className="status-message status-message--critical" role="alert">
          {apiError}
        </p>
      ) : null}
      {step === 0 ? (
        <section className="task-panel stack">
          <p>
            Synthetic identity check passed for demo policyholder{' '}
            {policyholderName ?? 'this session'}.
          </p>
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={consentChecked}
              onChange={(event) => setConsentChecked(event.target.checked)}
            />
            I agree to the synthetic cover consent (version {CONSENT_VERSION}).
          </label>
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={dataProcessingChecked}
              onChange={(event) => setDataProcessingChecked(event.target.checked)}
            />
            I hereby agree to have my data processed for this application and confirm I am the
            person I claim to be.
          </label>
          <div className="action-row">
            <Button variant="secondary" onClick={() => navigate(`/customer/quote/${quote.quoteId}`)}>
              Back
            </Button>
            <Button onClick={continueFromConsent}>Continue</Button>
          </div>
        </section>
      ) : null}
      {step === 1 ? (
        <section className="task-panel stack">
          <div className="field">
            <label htmlFor="payout-method">Payout method</label>
            <p className="field__hint">
              Choose where a claim payout will be sent if the rainfall trigger is met. No real
              account details are collected in this prototype.
            </p>
            <select
              id="payout-method"
              className="field__control"
              value={payoutMethod}
              onChange={(event) => setPayoutMethod(event.target.value)}
            >
              <option value="masked-upi">Masked UPI •••• 4821</option>
              <option value="masked-bank">Masked bank •••• 1092</option>
            </select>
          </div>
          <div className="action-row">
            <Button variant="secondary" onClick={() => setStep(0)}>
              Back
            </Button>
            <Button pending={submitting} pendingLabel="Completing…" onClick={finishOnboarding}>
              Confirm and continue
            </Button>
          </div>
        </section>
      ) : null}
      {submitting ? <LoadingRegion label="Completing onboarding" /> : null}
    </div>
  )
}
