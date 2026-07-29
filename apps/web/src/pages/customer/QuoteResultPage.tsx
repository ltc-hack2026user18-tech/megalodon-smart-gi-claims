import { useMemo } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { getPolicyholderName, getQuote } from '../../api/session-store'
import {
  formatDateRange,
  formatDateTime,
  formatMinorUnits,
  locationLabel,
  triggerPhrase,
} from '../../content/format'
import { Button } from '../../components/Button'
import { DefinitionList } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { usePageTitle } from '../../hooks/usePageTitle'

export function QuoteResultPage() {
  const { quoteId = '' } = useParams()
  const navigate = useNavigate()
  const quote = useMemo(() => getQuote(quoteId), [quoteId])
  const policyholderName = useMemo(() => getPolicyholderName(quoteId), [quoteId])
  usePageTitle('Your quote')

  if (!quote) {
    return (
      <div className="page page--narrow">
        <PageHeader
          title="Quote not found"
          description="Start a new quote if this link is from an earlier session."
        />
        <Button onClick={() => navigate('/customer/quote')}>Get a new quote</Button>
      </div>
    )
  }

  const expired = new Date(quote.expiresAt).getTime() <= Date.now()
  const expiringSoon =
    !expired &&
    new Date(quote.expiresAt).getTime() - Date.now() < 5 * 60 * 1000

  return (
    <div className="page page--narrow page--transaction">
      <p className="section-eyebrow">Quote ready</p>
      <PageHeader
        title={quote.productDisplayName}
        description="Check the cost, benefit, dates, and trigger before continuing."
      />
      {expired ? (
        <p className="status-message status-message--warning" role="status">
          This quote has expired. Get a new quote to continue.
        </p>
      ) : null}
      {expiringSoon ? (
        <p className="status-message status-message--warning" role="status">
          This quote expires soon at {formatDateTime(quote.expiresAt)}.
        </p>
      ) : null}
      <DefinitionList
        className="summary-grid summary-grid--quote"
        items={[
          ...(policyholderName ? [{ term: 'Policyholder', detail: policyholderName }] : []),
          { term: 'Total premium', detail: formatMinorUnits(quote.totalPremiumMinorUnits) },
          {
            term: 'Premium breakdown',
            detail: `${formatMinorUnits(quote.basePremiumMinorUnits)} premium plus ${formatMinorUnits(quote.taxMinorUnits)} tax`,
          },
          { term: 'Fixed benefit', detail: formatMinorUnits(quote.benefitMinorUnits) },
          {
            term: 'Cover dates',
            detail: formatDateRange(quote.coverStartsAt, quote.coverEndsAt),
          },
          { term: 'Location', detail: locationLabel(quote.locationBucket) },
          {
            term: 'Rainfall trigger',
            detail: triggerPhrase(quote.triggerThreshold, quote.triggerUnit),
          },
        ]}
      />
      <section className="terms-panel stack">
        <h2>What is covered</h2>
        <p>Fixed benefit when verified rainfall reaches the trigger during your cover dates.</p>
        <h2>What is not covered</h2>
        <p>
          Gradual drought, non-weather losses, and conditions outside your selected cover
          dates.
        </p>
        <p className="fine-print">
          Basis risk applies because area rainfall may differ from your exact location.
        </p>
      </section>
      <div className="action-row">
        <Button
          disabled={expired}
          onClick={() => navigate(`/customer/onboarding/${quote.quoteId}`)}
        >
          Continue
        </Button>
        <Link className="text-link" to="/customer/quote">
          Change quote details
        </Link>
      </div>
    </div>
  )
}
