import { useCallback, useEffect, useState } from 'react'

import { api, describeError } from '../api'
import type { DashboardData, ReconciliationResult } from '../types'

export type DashboardState =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'ready'; data: DashboardData; refreshedAt: Date }

export function useDashboard(pollIntervalMs = 30_000) {
  const [state, setState] = useState<DashboardState>({ status: 'loading' })
  const [refreshError, setRefreshError] = useState<string | null>(null)
  const [running, setRunning] = useState(false)
  const [lastRun, setLastRun] = useState<ReconciliationResult | null>(null)
  const [runError, setRunError] = useState<string | null>(null)

  const refresh = useCallback(async () => {
    try {
      const [summary, categories, accuracy] = await Promise.all([
        api.summary(),
        api.categories(),
        api.accuracy(),
      ])
      setState({ status: 'ready', data: { summary, categories, accuracy }, refreshedAt: new Date() })
      setRefreshError(null)
    } catch (error) {
      const message = describeError(error)
      // Keep showing the last good data if a background refresh fails.
      setState((previous) => (previous.status === 'ready' ? previous : { status: 'error', message }))
      setRefreshError(message)
    }
  }, [])

  useEffect(() => {
    void refresh()
    const timer = window.setInterval(() => void refresh(), pollIntervalMs)
    return () => window.clearInterval(timer)
  }, [refresh, pollIntervalMs])

  const runReconciliation = useCallback(async () => {
    setRunning(true)
    setRunError(null)
    try {
      setLastRun(await api.reconcile())
      await refresh()
    } catch (error) {
      setRunError(describeError(error))
    } finally {
      setRunning(false)
    }
  }, [refresh])

  return { state, refreshError, running, lastRun, runError, runReconciliation }
}