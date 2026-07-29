import { type FormEvent, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiClientError } from '../../api/errors'
import {
  clearIdempotencyIntent,
  idempotencyKeyForIntent,
} from '../../api/idempotency'
import { saveQuote, savePolicyholderName } from '../../api/session-store'
import { createQuote, listProducts } from '../../api/services'
import type { Product } from '../../api/types'
import { Button } from '../../components/Button'
import { TextField } from '../../components/TextField'
import { ErrorSummary } from '../../components/ErrorSummary'
import { PageHeader } from '../../components/PageHeader'
import { locationLabel } from '../../content/format'
import { usePageTitle } from '../../hooks/usePageTitle'

function toIsoDate(date: string, endOfDay = false): string {
  return endOfDay
    ? `${date}T23:59:59.000Z`
    : `${date}T00:00:00.000Z`
}

function utcDateString(offsetDays = 0): string {
  const date = new Date()
  date.setUTCHours(0, 0, 0, 0)
  date.setUTCDate(date.getUTCDate() + offsetDays)
  return date.toISOString().slice(0, 10)
}

export function QuotePage() {
  usePageTitle('Get a quote')
  const navigate = useNavigate()
  const [products, setProducts] = useState<Product[]>([])
  const [productVersion, setProductVersion] = useState('')
  const [locationBucket, setLocationBucket] = useState('')
  const [fullName, setFullName] = useState('')
  const [coverStart, setCoverStart] = useState(() => utcDateString(0))
  const [coverEnd, setCoverEnd] = useState(() => utcDateString(7))
  const [benefitRupees, setBenefitRupees] = useState('10000')
  const [errors, setErrors] = useState<string[]>([])
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [submitting, setSubmitting] = useState(false)
  const [apiError, setApiError] = useState<string | null>(null)
  const [loadingProducts, setLoadingProducts] = useState(true)
  const selectedProduct = products.find(
    (product) => product.productVersion === productVersion,
  )

  useEffect(() => {
    let active = true
    listProducts()
      .then((availableProducts) => {
        if (!active) return
        setProducts(availableProducts)
        const firstProduct = availableProducts[0]
        if (firstProduct) {
          setProductVersion(firstProduct.productVersion)
          setLocationBucket(firstProduct.supportedLocationBuckets[0] ?? '')
        }
      })
      .catch(() => {
        if (active) setApiError('Unable to load available cover options.')
      })
      .finally(() => {
        if (active) setLoadingProducts(false)
      })
    return () => {
      active = false
    }
  }, [])

  function selectProduct(nextProductVersion: string) {
    setProductVersion(nextProductVersion)
    const nextProduct = products.find(
      (product) => product.productVersion === nextProductVersion,
    )
    setLocationBucket(nextProduct?.supportedLocationBuckets[0] ?? '')
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    setErrors([])
    setFieldErrors({})
    setApiError(null)

    const nextFieldErrors: Record<string, string> = {}
    if (!fullName.trim()) nextFieldErrors.fullName = 'Enter your full name'
    if (!selectedProduct) nextFieldErrors.product = 'Select an available product'
    if (!locationBucket) nextFieldErrors.location = 'Select an available location'
    if (!coverStart) nextFieldErrors.coverStart = 'Enter a cover start date'
    if (!coverEnd) nextFieldErrors.coverEnd = 'Enter a cover end date'
    const benefit = Number.parseInt(benefitRupees, 10)
    const minimumBenefitRupees = selectedProduct
      ? selectedProduct.minimumBenefitMinorUnits / 100
      : 1
    const maximumBenefitRupees = selectedProduct
      ? selectedProduct.maximumBenefitMinorUnits / 100
      : Number.MAX_SAFE_INTEGER
    if (
      !Number.isFinite(benefit) ||
      benefit < minimumBenefitRupees ||
      benefit > maximumBenefitRupees
    ) {
      nextFieldErrors.benefit = 'Enter a valid benefit amount in rupees'
    }
    if (coverStart && coverEnd && coverEnd <= coverStart) {
      nextFieldErrors.coverEnd = 'Cover end must be after cover start'
    }
    if (
      selectedProduct &&
      coverStart &&
      coverEnd &&
      coverEnd > coverStart
    ) {
      const startMs = Date.parse(`${coverStart}T00:00:00.000Z`)
      const endMs = Date.parse(`${coverEnd}T23:59:59.000Z`)
      const durationDays = (endMs - startMs) / (24 * 60 * 60 * 1000)
      if (durationDays > selectedProduct.maximumCoverDurationDays) {
        nextFieldErrors.coverEnd = `Cover period can be at most ${selectedProduct.maximumCoverDurationDays} days`
      }
    }
    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors)
      setErrors(Object.values(nextFieldErrors))
      return
    }

    setSubmitting(true)
    try {
      const body = {
        productVersion,
        locationBucket,
        coverStartsAt: toIsoDate(coverStart),
        coverEndsAt: toIsoDate(coverEnd, true),
        benefitMinorUnits: benefit * 100,
      }
      const quote = await createQuote(
        body,
        idempotencyKeyForIntent('create-quote', body),
      )
      clearIdempotencyIntent('create-quote')
      saveQuote(quote)
      savePolicyholderName(quote.quoteId, fullName.trim())
      navigate(`/customer/quote/${quote.quoteId}`)
    } catch (error) {
      if (error instanceof ApiClientError) {
        if (error.ui.fieldErrors) {
          setFieldErrors(error.ui.fieldErrors)
          setErrors(Object.values(error.ui.fieldErrors))
        } else {
          setApiError(error.ui.message)
        }
      } else {
        setApiError('Unable to reach the quoting service.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="page page--quote">
      <section className="quote-intro">
        <p className="section-eyebrow">
          {selectedProduct?.displayName ?? 'Parametric cover'}
        </p>
        <PageHeader
          title="Get cover"
          description={
            selectedProduct?.useCase ??
            'Choose a short cover period and a fixed benefit amount.'
          }
        />
        <dl className="quote-highlights" aria-label="Cover highlights">
          <div>
            <dt>Rainfall trigger</dt>
            <dd>
              {selectedProduct
                ? `${selectedProduct.triggerThreshold} ${selectedProduct.triggerUnit}`
                : 'Loading'}
            </dd>
          </div>
          <div>
            <dt>Claim assessment</dt>
            <dd>Automatic</dd>
          </div>
          <div>
            <dt>Payout</dt>
            <dd>Fixed benefit</dd>
          </div>
        </dl>
      </section>
      <div className="quote-layout">
        <form className="quote-form stack" onSubmit={onSubmit} noValidate>
          <div>
            <p className="section-eyebrow">Your cover</p>
            <h2>Get a quote</h2>
            <p className="quote-form__intro">
              We only need the area, dates, and benefit you want. No real identity or
              payment details are collected in this prototype.
            </p>
          </div>
          <ErrorSummary errors={errors} fieldIds={Object.keys(fieldErrors)} />
          {apiError ? (
            <p className="status-message status-message--critical" role="alert">
              {apiError}
            </p>
          ) : null}
        <TextField
          id="fullName"
          name="fullName"
          label="Full name"
          type="text"
          required
          value={fullName}
          hint="Shown on your quote and policy document in this prototype. No identity verification is performed."
          error={fieldErrors.fullName}
          onChange={(event) => setFullName(event.target.value)}
        />
        <div className="field">
          <label htmlFor="product">Product</label>
          <select
            id="product"
            className="field__control"
            value={productVersion}
            disabled={loadingProducts}
            aria-describedby={fieldErrors.product ? 'product-error' : undefined}
            onChange={(event) => selectProduct(event.target.value)}
          >
            {loadingProducts ? <option value="">Loading products</option> : null}
            {products.map((product) => (
              <option key={product.productVersion} value={product.productVersion}>
                {product.displayName}
              </option>
            ))}
          </select>
          {fieldErrors.product ? (
            <p id="product-error" className="field__error">{fieldErrors.product}</p>
          ) : null}
        </div>
        <div className="field">
          <label htmlFor="location">Location</label>
          <select
            id="location"
            className="field__control"
            value={locationBucket}
            disabled={!selectedProduct}
            aria-describedby={fieldErrors.location ? 'location-error' : undefined}
            onChange={(event) => setLocationBucket(event.target.value)}
          >
            {selectedProduct?.supportedLocationBuckets.map((location) => (
              <option key={location} value={location}>
                {locationLabel(location)}
              </option>
            ))}
          </select>
          {fieldErrors.location ? (
            <p id="location-error" className="field__error">{fieldErrors.location}</p>
          ) : null}
        </div>
          <div className="quote-form__dates">
            <TextField
              id="coverStart"
              name="coverStart"
              label="Cover start"
              type="date"
              required
              value={coverStart}
              error={fieldErrors.coverStart}
              onChange={(event) => setCoverStart(event.target.value)}
            />
            <TextField
              id="coverEnd"
              name="coverEnd"
              label="Cover end"
              type="date"
              required
              value={coverEnd}
              error={fieldErrors.coverEnd}
              onChange={(event) => setCoverEnd(event.target.value)}
            />
          </div>
        <TextField
          id="benefit"
          name="benefit"
          label="Benefit amount (rupees)"
          type="number"
          min={selectedProduct ? selectedProduct.minimumBenefitMinorUnits / 100 : 1}
          max={selectedProduct?.maximumBenefitMinorUnits
            ? selectedProduct.maximumBenefitMinorUnits / 100
            : undefined}
          required
          value={benefitRupees}
          hint={
            selectedProduct
              ? `Fixed payout if the rainfall trigger is met. Allowed ₹${(
                  selectedProduct.minimumBenefitMinorUnits / 100
                ).toLocaleString('en-IN')}–₹${(
                  selectedProduct.maximumBenefitMinorUnits / 100
                ).toLocaleString('en-IN')}. Cover up to ${selectedProduct.maximumCoverDurationDays} days.`
              : 'Fixed payout if the rainfall trigger is met.'
          }
          error={fieldErrors.benefit}
          onChange={(event) => setBenefitRupees(event.target.value)}
        />
          <Button type="submit" pending={submitting} pendingLabel="Getting quote…">
            Get a quote
          </Button>
        </form>
        <aside className="quote-explainer" aria-labelledby="how-cover-works">
          <p className="quote-explainer__measure" aria-hidden="true">
            {selectedProduct?.triggerThreshold ?? '—'}
          </p>
          <p className="quote-explainer__unit" aria-hidden="true">
            {selectedProduct?.triggerUnit ?? 'mm'} rainfall
          </p>
          <h2 id="how-cover-works">How this cover works</h2>
          <ol>
            <li>You choose the dates and fixed benefit.</li>
            <li>An authorized weather source provides an area-level reading.</li>
            <li>The policy rule approves or explains the outcome.</li>
          </ol>
          <div className="quote-explainer__note">
            <h3>Know the limitation</h3>
            <p>
              {selectedProduct?.basisRiskNotice ??
                'Area rainfall can differ from conditions at your property.'}
            </p>
          </div>
        </aside>
      </div>
    </div>
  )
}
