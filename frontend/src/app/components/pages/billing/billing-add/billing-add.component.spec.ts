import { waitForAsync, ComponentFixture, TestBed } from '@angular/core/testing';

import { BillingAddComponent } from './billing-add.component';
import { Dish } from '../../../../dtos/dish';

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
});
