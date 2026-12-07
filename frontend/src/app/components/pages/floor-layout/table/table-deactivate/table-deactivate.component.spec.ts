import { waitForAsync, ComponentFixture, TestBed } from '@angular/core/testing';
import { TableDeactivateComponent } from './table-deactivate.component';
import { Table } from '../../../../../dtos/table';
import { CenterCoordinates } from '../../../../../dtos/center-coordinates';
import { Reservation } from '../../../../../dtos/reservation';

describe('TableDeactivateComponent', () => {
  let component: TableDeactivateComponent;
  let fixture: ComponentFixture<TableDeactivateComponent>;

  beforeEach(waitForAsync(() => {
    TestBed.configureTestingModule({
      imports: [TableDeactivateComponent]
    }).compileComponents();
  }));

  beforeEach(() => {
    fixture = TestBed.createComponent(TableDeactivateComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('table', new Table(
      1, 1, 4, 'Window', true, new CenterCoordinates(0.5, 0.5)
    ));
    fixture.componentRef.setInput('reservations', [] as Reservation[]);
    fixture.detectChanges();
  });

  it('prevents deactivation while a future reservation uses multiple tables', () => {
    const first = new Table(1, 1, 4, 'Window', true, new CenterCoordinates(0.5, 0.5));
    const second = new Table(2, 2, 4, 'Middle', true, new CenterCoordinates(0.7, 0.5));
    const shared = new Reservation(
      10, 'Guest', 6, '', '', '2030-01-03T10:00:00', '2030-01-03T11:00:00',
      [first, second]
    );
    fixture.componentRef.setInput('reservations', [shared]);
    fixture.detectChanges();

    const deactivateButton: HTMLButtonElement = fixture.nativeElement.querySelector('.btn-danger');
    expect(component.hasMultiTableReservations).toBeTrue();
    expect(deactivateButton.disabled).toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('Deactivation is blocked');
  });

  it('retains the existing deactivation action for single-table reservations', () => {
    const first = new Table(1, 1, 4, 'Window', true, new CenterCoordinates(0.5, 0.5));
    const single = new Reservation(
      11, 'Guest', 2, '', '', '2030-01-03T10:00:00', '2030-01-03T11:00:00',
      [first]
    );
    fixture.componentRef.setInput('reservations', [single]);
    fixture.detectChanges();

    const deactivateButton: HTMLButtonElement = fixture.nativeElement.querySelector('.btn-danger');
    expect(component.hasMultiTableReservations).toBeFalse();
    expect(deactivateButton.disabled).toBeFalse();
  });

  it('should create with the supplied table and reservations', () => {
    expect(component).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('table 1');
    expect(fixture.nativeElement.textContent).toContain('There are 0 reservations');
  });
});
