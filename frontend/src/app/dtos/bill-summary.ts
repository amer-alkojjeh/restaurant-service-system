export interface BillSummary {
  id: number;
  invoiceId: string;
  paidAt: string;
  totalCost: number;
  reservationStartedAt: string | null;
  servedTables: string | null;
}
