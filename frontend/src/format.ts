const counts = new Intl.NumberFormat('en-IN')
const amounts = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 })

export const formatCount = (value: number): string => counts.format(value)

export const formatAmount = (value: number): string => `₹${amounts.format(value)}`

export const formatPercent = (ratio: number | null): string =>
  ratio === null ? '—' : `${(ratio * 100).toFixed(2)}%`

export const formatTime = (date: Date): string =>
  date.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', second: '2-digit' })

export const humanize = (value: string): string => value.replaceAll('_', ' ').toLowerCase()