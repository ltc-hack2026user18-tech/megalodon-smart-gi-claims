import { useEffect, useRef } from 'react'

type ErrorSummaryProps = {
  title?: string
  errors: string[]
  fieldIds?: string[]
}

export function ErrorSummary({
  title = 'There is a problem',
  errors,
  fieldIds,
}: ErrorSummaryProps) {
  const summaryRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (errors.length > 0) {
      summaryRef.current?.focus()
    }
  }, [errors])

  if (errors.length === 0) {
    return null
  }

  return (
    <div ref={summaryRef} className="error-summary" role="alert" tabIndex={-1}>
      <h2>{title}</h2>
      <ul>
        {errors.map((error, index) => {
          const fieldId = fieldIds?.[index]
          return (
            <li key={`${error}-${index}`}>
              {fieldId ? <a href={`#${fieldId}`}>{error}</a> : error}
            </li>
          )
        })}
      </ul>
    </div>
  )
}
