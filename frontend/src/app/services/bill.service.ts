import { Injectable } from '@angular/core';
import {Dish} from '../dtos/dish';
import {Observable} from 'rxjs';
import {HttpClient, HttpHeaders} from '@angular/common/http';
import {Globals} from '../global/globals';
import {Bill} from '../dtos/bill';
import {BillSummary} from '../dtos/bill-summary';

@Injectable({
  providedIn: 'root'
})
export class BillService {

  private readonly billsBaseUri: string;

  constructor(private httpClient: HttpClient, private globals: Globals) {
    this.billsBaseUri = this.globals.backendUri + '/bills';
  }

  /**
   * A method to buy dishes
   */
  buyDishes(bill: Bill, idempotencyKey?: string): Observable<unknown[]> {
    const options = idempotencyKey
      ? {headers: new HttpHeaders({'Idempotency-Key': idempotencyKey})}
      : undefined;
    return this.httpClient.post<unknown[]>(this.billsBaseUri, bill, options);
  }

  /**
   * Loads all bills from the backend
   */
  getBills(): Observable<BillSummary[]> {
    console.log('Get all bills');
    return this.httpClient.get<BillSummary[]>(this.billsBaseUri);
  }

  /**
   * Load invoice as pdf
   * @param invoiceId id of the invoice
   */
  getInvoicePdf(invoiceId: string): Observable<Bill> {
    return this.httpClient.get<Bill>(this.billsBaseUri + '/' + invoiceId);
  }
}
