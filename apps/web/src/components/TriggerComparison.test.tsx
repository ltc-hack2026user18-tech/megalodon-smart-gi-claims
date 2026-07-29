import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { TriggerComparison } from './TriggerComparison'

describe('TriggerComparison', () => {
  it('shows trigger and observed rainfall values', () => {
    render(
      <TriggerComparison
        thresholdMillimetres={50}
        observedMillimetres={58}
        outcomeLabel="Trigger met"
      />,
    )
    expect(screen.getByText('Rainfall trigger comparison')).toBeInTheDocument()
    expect(screen.getByText('50 mm')).toBeInTheDocument()
    expect(screen.getByText('58 mm')).toBeInTheDocument()
    expect(screen.getByText('Trigger met')).toBeInTheDocument()
  })
})
