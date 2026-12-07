import {ApplicationUser} from './application-user';
import { Dish } from './dish';

export class Bill {
  constructor(
    public id: number,
    public invoiceId: string | null,
    public pdf: string,
    public totalCost: number,
    public paidAt: string,
    public user: ApplicationUser,
    public dishes: Dish[],
    public reservationStartedAt: string,
    public servedTables: string
  ) {
  }
}
