import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ConversationThread } from '../../core/messaging.service';
import { ConversationPage } from './conversation.page';

describe('ConversationPage', () => {
  let http: HttpTestingController;

  const thread = (over: Partial<ConversationThread> = {}): ConversationThread => ({
    requestId: 'r-1',
    title: 'Fuite sous l’évier',
    otherName: 'Ali Plomberie',
    messages: [
      { id: 'm-1', mine: true, senderName: 'Yasmine M.', body: 'Bonjour, êtes-vous libre jeudi ?', sentAt: '2026-12-08T09:00:00Z' },
      { id: 'm-2', mine: false, senderName: 'Ali Plomberie', body: 'Oui, jeudi 10 h.', sentAt: '2026-12-08T09:05:00Z' },
    ],
    ...over,
  });

  async function render() {
    TestBed.configureTestingModule({
      imports: [ConversationPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ConversationPage);
    fixture.componentRef.setInput('id', 'r-1');
    fixture.detectChanges();
    http.expectOne('/api/conversations/r-1').flush(thread());
    fixture.detectChanges();
    await fixture.whenStable();
    return fixture;
  }

  afterEach(() => {
    http.verify();
    TestBed.resetTestingModule();
  });

  it('shows the history, with my messages labelled "Vous"', async () => {
    const fixture = await render();
    const items = (fixture.nativeElement as HTMLElement).querySelectorAll('.messages li');
    expect(items.length).toBe(2);
    expect(items[0].classList).toContain('mine');
    expect(items[0].textContent).toContain('Vous');
    expect(items[1].textContent).toContain('Ali Plomberie');
  });

  it('sends a message and shows the updated conversation', async () => {
    const fixture = await render();
    fixture.componentInstance.draft = '  Parfait, à jeudi.  ';
    fixture.componentInstance.send();

    const req = http.expectOne('/api/conversations/r-1/messages');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ body: 'Parfait, à jeudi.' });
    req.flush(thread());
    expect(fixture.componentInstance.draft).toBe('');
  });
});
