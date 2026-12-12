import { waitForAsync, ComponentFixture, TestBed } from '@angular/core/testing';
import { TableEditComponent } from './table-edit.component';
import { Table } from '../../../../../dtos/table';
import { CenterCoordinates } from '../../../../../dtos/center-coordinates';

describe('TableEditComponent', () => {
  let component: TableEditComponent;
  let fixture: ComponentFixture<TableEditComponent>;

  beforeEach(waitForAsync(() => {
    TestBed.configureTestingModule({
      imports: [TableEditComponent]
    }).compileComponents();
  }));

  beforeEach(() => {
    fixture = TestBed.createComponent(TableEditComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('table', new Table(
      1, 1, 4, 'Window', true, new CenterCoordinates(0.5, 0.5)
    ));
    fixture.detectChanges();
  });

  it('should create with the supplied table', () => {
    expect(component).toBeTruthy();
    expect(component['tableForm'].get('id')?.value).toBe(1);
    expect(component['tableForm'].get('tableNum')?.value).toBe(1);
  });
});
