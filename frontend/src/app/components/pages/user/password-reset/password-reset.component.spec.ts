import { waitForAsync, ComponentFixture, TestBed } from '@angular/core/testing';
import { PasswordResetComponent } from './password-reset.component';
import { ApplicationUser } from '../../../../dtos/application-user';

describe('PasswordResetComponent', () => {
  let component: PasswordResetComponent;
  let fixture: ComponentFixture<PasswordResetComponent>;

  beforeEach(waitForAsync(() => {
    TestBed.configureTestingModule({
      imports: [PasswordResetComponent]
    }).compileComponents();
  }));

  beforeEach(() => {
    fixture = TestBed.createComponent(PasswordResetComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('user', new ApplicationUser(
      1, 'waiter@example.test', '', 'Test', 'Waiter', 1234567890, false, false
    ));
    fixture.detectChanges();
  });

  it('should create with the supplied user', () => {
    expect(component).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Test Waiter');
  });
});
