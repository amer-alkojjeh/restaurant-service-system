// Initialize the Angular testing environment and load the repository's spec files.
import 'zone.js/testing';
import { getTestBed } from '@angular/core/testing';
import { NgModule } from '@angular/core';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { NgbActiveModal } from '@ng-bootstrap/ng-bootstrap';
import {
  BrowserDynamicTestingModule,
  platformBrowserDynamicTesting
} from '@angular/platform-browser-dynamic/testing';

@NgModule({
  imports: [BrowserDynamicTestingModule, HttpClientTestingModule, RouterTestingModule],
  providers: [NgbActiveModal]
})
class RestaurantTestingModule {}

getTestBed().initTestEnvironment(
  RestaurantTestingModule,
  platformBrowserDynamicTesting()
);

import './app/app.component.spec';
import './app/components/alert/alert-content-for-ngb-modal/alert-content-for-ngb-modal.component.spec';
import './app/components/alert/alert.component.spec';
import './app/components/date-selector/date-selector.component.spec';
import './app/components/duration-selector/duration-selector.component.spec';
import './app/components/footer/footer.component.spec';
import './app/components/header/header.component.spec';
import './app/components/pages/billing/billing-add/billing-add.component.spec';
import './app/components/pages/billing/billing.component.spec';
import './app/components/pages/dish/dish-add/dish-add.component.spec';
import './app/components/pages/dish/dish.component.spec';
import './app/components/pages/floor-layout/floor-layout.component.spec';
import './app/components/pages/floor-layout/table/table-add/table-add.component.spec';
import './app/components/pages/floor-layout/table/table-deactivate/table-deactivate.component.spec';
import './app/components/pages/floor-layout/table/table-edit/table-edit.component.spec';
import './app/components/pages/floor-layout/table/table-resolve-conflict/table-resolve-conflict.component.spec';
import './app/components/pages/floor-layout/table/table.component.spec';
import './app/components/pages/home/home.component.spec';
import './app/components/pages/login/login.component.spec';
import './app/components/pages/message/message.component.spec';
import './app/components/pages/reservation/reservation-add/reservation-add.component.spec';
import './app/components/pages/reservation/reservation-finish/reservation-finish.component.spec';
import './app/components/pages/reservation/reservation.component.spec';
import './app/components/pages/user/password-reset/password-reset.component.spec';
import './app/components/pages/user/user-add/user-add.component.spec';
import './app/components/pages/user/user.component.spec';
import './app/components/time-selector/time-selector.component.spec';
import './app/guards/auth.guard.spec';
import './app/services/application-user.service.spec';
import './app/services/auth.service.spec';
import './app/services/bill.service.spec';
import './app/services/floor-layout.service.spec';
import './app/services/message.service.spec';
import './app/services/reservation.service.spec';
import './app/services/time-utils.service.spec';
