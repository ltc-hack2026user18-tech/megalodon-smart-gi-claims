import { describe, expect, it } from 'vitest'
import { DEVELOPMENT_PERSONAS } from './development-personas'
import {
  nextPathAfterPersonaChange,
  pathMatchesPersonaWorkspace,
  workspaceHomeForPersona,
} from './demo-workspace'

const meera = DEVELOPMENT_PERSONAS.find((item) => item.id === 'meera')!
const arjun = DEVELOPMENT_PERSONAS.find((item) => item.id === 'arjun')!
const maker = DEVELOPMENT_PERSONAS.find((item) => item.id === 'reviewer-maker')!
const checker = DEVELOPMENT_PERSONAS.find((item) => item.id === 'reviewer-checker')!
const payout = DEVELOPMENT_PERSONAS.find((item) => item.id === 'payout-operator')!

describe('demo workspace navigation', () => {
  it('sends workforce personas to the right operations home', () => {
    expect(workspaceHomeForPersona(arjun)).toBe('/operations')
    expect(workspaceHomeForPersona(maker)).toBe('/operations/work-items?type=REVIEW')
    expect(workspaceHomeForPersona(checker)).toBe('/operations/work-items?type=REVIEW')
    expect(workspaceHomeForPersona(payout)).toBe('/operations')
  })

  it('sends customers to quote home', () => {
    expect(workspaceHomeForPersona(meera)).toBe('/customer/quote')
  })

  it('detects matching workspaces', () => {
    expect(pathMatchesPersonaWorkspace('/operations/policies/abc', arjun)).toBe(true)
    expect(pathMatchesPersonaWorkspace('/operations/work-items', maker)).toBe(true)
    expect(pathMatchesPersonaWorkspace('/customer/quote', meera)).toBe(true)
    expect(pathMatchesPersonaWorkspace('/customer/quote', arjun)).toBe(false)
  })

  it('navigates each persona to its home, except maker/checker on an open review', () => {
    expect(nextPathAfterPersonaChange('/customer/quote', arjun)).toBe('/operations')
    expect(nextPathAfterPersonaChange('/customer/quote', maker)).toBe(
      '/operations/work-items?type=REVIEW',
    )
    expect(nextPathAfterPersonaChange('/operations', meera)).toBe('/customer/quote')
    expect(nextPathAfterPersonaChange('/operations', maker)).toBe(
      '/operations/work-items?type=REVIEW',
    )
    expect(nextPathAfterPersonaChange('/operations/policies/1', maker)).toBe(
      '/operations/work-items?type=REVIEW',
    )
    expect(
      nextPathAfterPersonaChange('/operations/work-items', maker, '?type=REVIEW'),
    ).toBeNull()
    expect(nextPathAfterPersonaChange('/operations/reviews/1', checker)).toBeNull()
    expect(nextPathAfterPersonaChange('/operations/reviews/1', maker)).toBeNull()
    expect(nextPathAfterPersonaChange('/operations/reviews/1', arjun)).toBe('/operations')
    expect(nextPathAfterPersonaChange('/customer/policies/1', meera)).toBe('/customer/quote')
  })
})
