import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { StatusPill } from './StatusPill'

describe('StatusPill', () => {
  it('maps customer-facing claim status text', () => {
    render(<StatusPill code="CLAIM_SETTLED" audience="customer" />)
    expect(screen.getByText('Payout completed')).toBeInTheDocument()
  })

  it('maps operations-facing status text', () => {
    render(<StatusPill code="CLAIM_SETTLED" audience="operations" />)
    expect(screen.getByText('Claim settled')).toBeInTheDocument()
  })
})
