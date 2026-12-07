import {Component, OnInit, Input} from '@angular/core';
import {AlertService} from '../../../../services/alert.service';
import {Dish} from '../../../../dtos/dish';
import {BillService} from '../../../../services/bill.service';
import {DishService} from '../../../../services/dish.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {Reservation} from 'src/app/dtos/reservation';
import {NgForOf, NgIf} from '@angular/common';
import {Bill} from 'src/app/dtos/bill';
import {TimeUtilsService} from 'src/app/services/time-utils.service';
import {finalize, take} from 'rxjs';

@Component({
  selector: 'app-billing-add',
  templateUrl: './billing-add.component.html',
  standalone: true,
  imports: [
    NgIf,
    NgForOf
  ],
  styleUrls: ['./billing-add.component.scss']
})
export class BillingAddComponent implements OnInit {

  @Input() reservation: Reservation;
  reservedTablesAsString: string;

  dishes: Dish[] = [];
  selectedDishCounts: { [dishId: number]: number } = {};
  protected selectedNumber: number[] = [];

  error: boolean = false;
  errorMessage: string = '';
  errorSuccessful: boolean = false;
  checkoutInProgress: boolean = false;
  private pendingCheckout?: {key: string; bill: Bill};

  constructor(private alertService: AlertService, private dishService: DishService, private billService: BillService, public activeModal: NgbActiveModal, private timeUtilService: TimeUtilsService) {
  }

  ngOnInit(): void {
    this.loadAllDishes();

    if (this.reservation) {
      const tableNumbers: string[] = [];
      for (const table of this.reservation.restaurantTables) {
        tableNumbers.push(table.tableNum.toString());
      }
      this.reservedTablesAsString = tableNumbers.join(', ');
    }
  }

  /**
   * Load available dishes
   */
  public loadAllDishes(): void {
    console.log('Loading all dishes...');

    this.dishService.getAllDishes().pipe(
      take(1),
      finalize(() => {
        console.log('Finished attempting to load dishes.');
      })
    ).subscribe({
      next: (dishes: Dish[]) => {
        this.dishes = dishes;
        this.selectedNumber = new Array(dishes.length).fill(0);
      },
      error: (err) => {
        console.error('Failed to load dishes:', err);
        this.alertService.error('Unable to load dishes. Please try again later.');
      }
    });
  }

  formatReservationStartTime(): string {
    return this.timeUtilService.formatRestaurantLocalDateTime(this.reservation.startDateTime);
  }

  formatPrice(price: number): string {
    const euros = Math.floor(price / 100);
    const cents = (price % 100).toString().padStart(2, '0');
    return `${euros},${cents} €`;
  }

  /**
   * complete checkout all dishes
   */
  checkout() {
    if (this.checkoutInProgress) {
      return;
    }
    const selectedDishes: Dish[] = [];
    for (const dish of this.dishes) {
      const quantity = this.selectedDishCounts[dish.id] ?? 0;
      for (let count = 0; count < quantity; count++) {
        selectedDishes.push(dish);
      }
    }
    if (selectedDishes.length > 0) {
      this.buyDishes(selectedDishes);
    }
  }

  buyDishes(dishes: Dish[]) {
    if (this.checkoutInProgress) {
      return;
    }

    // A failed HTTP response does not establish that the transaction failed.
    // Preserve both the key and the original request body for a safe retry.
    if (!this.pendingCheckout) {
      const dateTime = this.timeUtilService.getCurrentLocalDateTimeAsIsoString();
      const bill: Bill = new Bill(undefined, null, undefined, undefined, dateTime,
        undefined, [...dishes], undefined, null);
      if (this.reservation) {
        bill.reservationStartedAt = this.timeUtilService.formatRestaurantLocalDateTime(this.reservation.startDateTime);
        bill.servedTables = this.reservedTablesAsString;
      }
      this.pendingCheckout = {key: crypto.randomUUID(), bill};
    }

    this.checkoutInProgress = true;
    this.billService.buyDishes(this.pendingCheckout.bill, this.pendingCheckout.key).pipe(
      finalize(() => this.checkoutInProgress = false)
    ).subscribe({
      next: () => {
        this.pendingCheckout = undefined;
        this.errorMessage = 'Checkout completed successfully';
        this.errorSuccessful = true;
        this.loadAllDishes();
        this.activeModal.close();
      },
      error: err => {
        // Keep the pending request for a retry with the same identity.
        this.defaultServiceErrorHandling(err);
      }
    });
  }


  private defaultServiceErrorHandling(error: any): void {
    this.error = true;
    if (error.status === 0) {
      this.errorMessage = 'Backend not reachable';
    } else if (!error.error?.message) {
      this.errorMessage = error.error?.error || 'Unknown error occurred';
    } else {
      this.errorMessage = error.error.message;
    }
  }


   selectDish(dish: Dish) {
    if (this.checkoutInProgress) {
      return;
    }
    // Editing the order begins a different logical checkout.
    this.pendingCheckout = undefined;
    const index = this.dishes.findIndex(d => d.id === dish.id);
    this.selectedNumber[index] += 1;

    if (!this.selectedDishCounts[dish.id]) {
      this.selectedDishCounts[dish.id] = 1;
    } else {
      this.selectedDishCounts[dish.id]++;
    }
  }

   unselectDish(dish: Dish) {
    if (this.checkoutInProgress) {
      return;
    }
    const index = this.dishes.findIndex(d => d.id === dish.id);
    if (this.selectedNumber[index] > 0) {
      this.pendingCheckout = undefined;
      this.selectedNumber[index] -= 1;
      this.selectedDishCounts[dish.id]--;

      if (this.selectedDishCounts[dish.id] <= 0) {
        delete this.selectedDishCounts[dish.id];
      }
    }
  }

}
