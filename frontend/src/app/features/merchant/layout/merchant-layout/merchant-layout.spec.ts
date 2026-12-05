import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MerchantLayout } from './merchant-layout';

describe('MerchantLayout', () => {
  let component: MerchantLayout;
  let fixture: ComponentFixture<MerchantLayout>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MerchantLayout],
      // The menu uses routerLink, which needs the router (provided by the app at runtime)
      providers: [provideRouter([])],
    }).compileComponents();

    fixture = TestBed.createComponent(MerchantLayout);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
