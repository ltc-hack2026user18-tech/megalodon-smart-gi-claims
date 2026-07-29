import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import { listPolicies, listProducts } from '../../api/services'
import { getPolicyCoverWindow, getPolicyholderName } from '../../api/session-store'
import type { PolicySummary, Product } from '../../api/types'
import { formatDate, formatMinorUnits } from '../../content/format'
import { Button } from '../../components/Button'
import { EmptyState, LoadingRegion } from '../../components/ContentBlocks'
import { PageHeader } from '../../components/PageHeader'
import { StatusPill } from '../../components/StatusPill'
import { usePageTitle } from '../../hooks/usePageTitle'

export function PoliciesPage() {
  usePageTitle('Your policies')
  const navigate = useNavigate()
  const [policies, setPolicies] = useState<PolicySummary[]>([])
  const [products, setProducts] = useState<Product[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    listProducts()
      .then((available) => {
        if (active) setProducts(available)
      })
      .catch(() => {
        /* the product version is shown instead; not journey blocking */
      })
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    async function load() {
      try {
        const page = await listPolicies()
        if (!controller.signal.aborted) {
          setPolicies(page.items)
        }
      } catch (caught) {
        if (!controller.signal.aborted) {
          setError(
            caught instanceof ApiClientError
              ? caught.ui.message
              : 'Unable to load your policies.',
          )
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false)
        }
      }
    }
    void load()
    return () => controller.abort()
  }, [])

  if (loading) {
    return <LoadingRegion label="Loading your policies" />
  }

  if (error) {
    return (
      <div className="page">
        <PageHeader title="Your policies" />
        <p className="status-message status-message--critical" role="alert">
          {error}
        </p>
      </div>
    )
  }

  if (policies.length === 0) {
    return (
      <div className="page">
        <PageHeader title="Your policies" />
        <EmptyState
          title="No policies yet"
          description="Get cover to see your policies here."
          action={<Button onClick={() => navigate('/customer/quote')}>Get cover</Button>}
        />
      </div>
    )
  }

  return (
    <div className="page page--policies">
      <PageHeader
        title="Your policies"
        description="See cover, claim, review, and payout status from one governed record."
      />
      <ul className="record-list policy-list">
        {policies.map((policy) => {
          const policyholderName = getPolicyholderName(policy.policyId)
          const coverWindow = getPolicyCoverWindow(policy.policyId)
          const productName =
            products.find((product) => product.productVersion === policy.productVersion)
              ?.displayName ?? policy.productVersion
          return (
            <li key={policy.policyId} className="record-list__item">
              <div className="policy-list__body">
                <p className="section-eyebrow">{productName}</p>
                <h2>Policy {policy.policyId.slice(0, 8).toUpperCase()}</h2>
                {policyholderName ? (
                  <p className="policy-list__holder">{policyholderName}</p>
                ) : null}
                <p className="policy-list__benefit">
                  {formatMinorUnits(policy.payoutAmountMinorUnits)} benefit
                </p>
                {coverWindow ? (
                  <p className="policy-list__expiry">
                    Cover ends {formatDate(coverWindow.endsAt)}
                  </p>
                ) : null}
                <StatusPill code={policy.claimStatus ?? policy.policyStatus} />
              </div>
              <Link className="btn btn--secondary" to={`/customer/policies/${policy.policyId}`}>
                View policy
              </Link>
            </li>
          )
        })}
      </ul>
    </div>
  )
}
