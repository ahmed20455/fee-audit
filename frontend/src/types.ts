export type AnomalyType = 'OVERCHARGE' | 'UNDERCHARGE' | 'ZERO_FEE' | 'DUPLICATE'

export interface Totals {
  totalTransactions: number
  totalFeesCharged: number
  flaggedTransactions: number
  flaggedSellers: number
}

export interface TypeBreakdown {
  type: AnomalyType
  anomalyCount: number
  feeImpact: number
}

export interface SellerAnomalies {
  sellerId: string
  anomalyCount: number
}

export interface Summary {
  totals: Totals
  byType: TypeBreakdown[]
  topSellers: SellerAnomalies[]
}

export interface CategoryRate {
  category: string
  txnCount: number
  flaggedCount: number
  discrepancyRate: number
  breached: boolean
}

export interface AccuracyOverall {
  labelled: number
  flagged: number
  truePositives: number
  recallScore: number | null
  precisionScore: number | null
}

export interface TypeAccuracy {
  anomalyType: AnomalyType
  labelled: number
  detected: number
  recallScore: number | null
}

export interface AccuracyReport {
  overall: AccuracyOverall
  byType: TypeAccuracy[]
}

export interface ReconciliationResult {
  feeMismatches: number
  duplicates: number
  totalFlagged: number
  durationMs: number
  finishedAt: string
}

export interface DashboardData {
  summary: Summary
  categories: CategoryRate[]
  accuracy: AccuracyReport
}