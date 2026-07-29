export function formatMinorUnits(amount: number, currency = 'INR'): string {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency,
    maximumFractionDigits: 0,
  }).format(amount / 100)
}

const DEMO_TIME_ZONE = 'Asia/Kolkata'

/** Single date format used across every page and the policy PDF: "28 Jul 2026". */
export function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    timeZone: DEMO_TIME_ZONE,
  })
}

/** Single date+time format used across every page: "28 Jul 2026, 14:05". */
export function formatDateTime(iso: string): string {
  return new Date(iso).toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    timeZone: DEMO_TIME_ZONE,
  })
}

export function formatDateRange(startIso: string, endIso: string): string {
  return `${formatDate(startIso)} \u2013 ${formatDate(endIso)}`
}

/**
 * Shared friendly rendering of coarse location buckets such as
 * `location:blr-zone-1`. Buckets are deliberately coarse for privacy, so the
 * label expands abbreviations rather than revealing a precise place.
 *
 * Mirrored by `locationLabel()` in PdfBoxPolicyDocumentGenerator.
 */
const LOCATION_WORDS: Record<string, string> = {
  blr: 'Bengaluru',
  mh: 'Maharashtra',
  ka: 'Karnataka',
  tn: 'Tamil Nadu',
}

/**
 * Customer-facing names for the buckets the catalogue actually offers.
 *
 * Buckets are deliberately coarse and opaque so a precise place never reaches
 * the ledger. The identifier is the commitment; this is only how we say it.
 */
const LOCATION_NAMES: Record<string, string> = {
  'blr-zone-1': 'Bengaluru — central',
  'blr-zone-100': 'Bengaluru — outer',
  'coastal-high': 'Coastal belt — high rainfall',
}

export function locationLabel(locationBucket: string): string {
  const stripped = locationBucket.replace(/^location:/, '')
  const named = LOCATION_NAMES[stripped.toLowerCase()]
  if (named) return named
  return stripped
    .split('-')
    .map((part) => {
      const expanded = LOCATION_WORDS[part.toLowerCase()]
      if (expanded) return expanded
      return part.charAt(0).toUpperCase() + part.slice(1)
    })
    .join(' ')
}

export function triggerPhrase(threshold: number, unit: string): string {
  return `${threshold} ${unit} or above`
}
