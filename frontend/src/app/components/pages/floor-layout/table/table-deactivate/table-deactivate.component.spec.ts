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

  it('should create with the supplied table and reservations', () => {
    expect(component).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('table 1');
    expect(fixture.nativeElement.textContent).toContain('There are 0 reservations');
  });
});
