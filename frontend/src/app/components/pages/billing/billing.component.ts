import {Component, OnInit} from '@angular/core';
import {AlertService} from '../../../services/alert.service';
import {BillSummary} from '../../../dtos/bill-summary';
import {BillService} from '../../../services/bill.service';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {BillingAddComponent} from './billing-add/billing-add.component';
import {NgForOf} from '@angular/common';
import {RouterLink, RouterLinkActive} from '@angular/router';
import {TimeUtilsService} from '../../../services/time-utils.service';

@Component({
  selector: 'app-billing',
  templateUrl: './billing.component.html',
  standalone: true,
  imports: [
        NgForOf,
    RouterLinkActive,
    RouterLink
  ],
  styleUrls: ['./billing.component.scss']
})
export class BillingComponent implements OnInit {

  error: boolean = false;
  errorMessage: string = '';

  constructor(private alertService: AlertService, private billService: BillService, private modalService: NgbModal, private timeUtilsService: TimeUtilsService) {
  }

  bills: BillSummary[];

  ngOnInit(): void {
    this.loadBills();
  }

  loadBills(): void {
    this.billService.getBills().subscribe({
      next: (bills: BillSummary[] = []) => {
        this.bills = bills;
        console.log('Invoice summaries loaded:', this.bills.length);
      },
      error: (err) => {
        console.error('Failed to load bills:', err);
        this.alertService.error(err);
      }
    });
  }


  openAddBill(): void {
    const modalRef = this.modalService.open(BillingAddComponent);

    modalRef.result.then(
      () => {
        console.log('Bill successfully created.');
        this.loadBills();
      },
      (reason) => {
        console.warn('Bill creation modal dismissed:', reason);
      }
    );
  }


  /**
   * get a pdf of bill
   * @param invoiceId of the invoice
   */
  formatPaidAt(paidAt: string | null): string {
    return this.timeUtilsService.formatRestaurantLocalDateTime(paidAt || '');
  }

  getInvoicePDF(invoiceId: string) {
    this.billService.getInvoicePdf(invoiceId).subscribe({
      next: (res) => {
        const byteCharacters = atob(res.pdf);
        const byteNumbers = new Array(byteCharacters.length);
        for (let i = 0; i < byteCharacters.length; i++) {
          byteNumbers[i] = byteCharacters.charCodeAt(i);
        }
        const byteArray = new Uint8Array(byteNumbers);
        const blob = new Blob([byteArray], {type: 'application/pdf'});
        const fileURL = URL.createObjectURL(blob);
        window.open(fileURL);
      },
      error: (error) => {
        this.defaultServiceErrorHandling(error);
      }
    });
  }

  formatPrice(price: number) {
    return price.toFixed(2) + ' €';
  }

  /**
   * error handling
   * @param error the error message
   */
  private defaultServiceErrorHandling(error: any) {
    this.error = true;
    if (typeof error.error === 'object') {
      this.errorMessage = error.error.error;
    } else {
      this.errorMessage = error.error;
    }
  }
}
