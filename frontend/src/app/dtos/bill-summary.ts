export interface BillSummary {
  id: number;
  invoiceId: string;
  paidAt: string | null;
  totalCost: number;
  reservationStartedAt: string | null;
  servedTables: string | null;
}
