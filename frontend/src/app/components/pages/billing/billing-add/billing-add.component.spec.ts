import { waitForAsync, ComponentFixture, TestBed } from '@angular/core/testing';

import { BillingAddComponent } from './billing-add.component';
import { Dish } from '../../../../dtos/dish';
import { BillService } from '../../../../services/bill.service';
import { throwError } from 'rxjs';

describe('ReservationAddComponent', () => {
  let component: BillingAddComponent;
  let fixture: ComponentFixture<BillingAddComponent>;

  beforeEach(waitForAsync(() => {
    TestBed.configureTestingModule({
      imports: [ BillingAddComponent ]
    })
    .compileComponents();
  }));

  beforeEach(() => {
    fixture = TestBed.createComponent(BillingAddComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('sends one checkout line per selected dish quantity', () => {
    const first = new Dish(1, 'Soup', 500, 'FOOD');
    const second = new Dish(2, 'Juice', 300, 'DRINK');
    component.dishes = [first, second];
    component.selectedDishCounts = {1: 3, 2: 2};
    const checkoutRequest = spyOn(component, 'buyDishes');

    component.checkout();

    expect(checkoutRequest).toHaveBeenCalledOnceWith([
      first, first, first, second, second
    ]);
  });

  it('blocks repeated checkout while a request is in progress', () => {
    component.dishes = [new Dish(1, 'Soup', 500, 'FOOD')];
    component.selectedDishCounts = {1: 1};
    component.checkoutInProgress = true;
    const checkoutRequest = spyOn(component, 'buyDishes');

    component.checkout();
    fixture.detectChanges();

    const addButton: HTMLButtonElement =
      fixture.nativeElement.querySelector('.modal-footer .btn-success');
    expect(checkoutRequest).not.toHaveBeenCalled();
    expect(addButton.disabled).toBeTrue();
  });
  it('reuses the same checkout identity and payload after a network error', () => {
    const soup = new Dish(1, 'Soup', 500, 'FOOD');
    component.dishes = [soup];
    component.selectedDishCounts = {1: 1};
    const billService = TestBed.inject(BillService);
    const request = spyOn(billService, 'buyDishes')
      .and.returnValue(throwError(() => ({status: 0})));

    component.checkout();
    component.checkout();

    expect(request).toHaveBeenCalledTimes(2);
    const first = request.calls.argsFor(0);
    const second = request.calls.argsFor(1);
    expect(first[1]).toMatch(/^[a-f0-9-]{36}$/);
    expect(second[1]).toBe(first[1]);
    expect(second[0]).toBe(first[0]);
    expect(second[0].paidAt).toBe(first[0].paidAt);
  });

  it('starts a new checkout identity when the selected order changes', () => {
    const soup = new Dish(1, 'Soup', 500, 'FOOD');
    component.dishes = [soup];
    component.selectedDishCounts = {1: 1};
    component['selectedNumber'] = [1];
    const request = spyOn(TestBed.inject(BillService), 'buyDishes')
      .and.returnValue(throwError(() => ({status: 0})));

    component.checkout();
    component.selectDish(soup);
    component.checkout();

    expect(request).toHaveBeenCalledTimes(2);
    expect(request.calls.argsFor(0)[1]).not.toBe(request.calls.argsFor(1)[1]);
    expect(request.calls.argsFor(0)[0].dishes.length).toBe(1);
    expect(request.calls.argsFor(1)[0].dishes.length).toBe(2);
  });

});
