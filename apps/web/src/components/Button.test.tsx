import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { Button } from './Button'

describe('Button', () => {
  it('renders primary label', () => {
    render(<Button>Get a quote</Button>)
    expect(screen.getByRole('button', { name: 'Get a quote' })).toBeInTheDocument()
  })

  it('shows pending state', () => {
    render(
      <Button pending pendingLabel="Submitting…">
        Submit
      </Button>,
    )
    expect(screen.getByRole('button', { name: 'Submitting…' })).toBeDisabled()
  })
})
