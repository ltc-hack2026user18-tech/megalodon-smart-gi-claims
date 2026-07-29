import type { ButtonHTMLAttributes, ReactNode } from 'react'

type Variant = 'primary' | 'secondary' | 'tertiary'

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: Variant
  pending?: boolean
  pendingLabel?: string
  children: ReactNode
}

export function Button({
  variant = 'primary',
  pending = false,
  pendingLabel,
  disabled,
  className = '',
  children,
  ...props
}: ButtonProps) {
  const classes = ['btn', `btn--${variant}`, className].filter(Boolean).join(' ')
  return (
    <button
      type={props.type ?? 'button'}
      className={classes}
      disabled={disabled || pending}
      aria-busy={pending || undefined}
      {...props}
    >
      {pending ? (pendingLabel ?? children) : children}
    </button>
  )
}
