package com.nearu.backend.appointment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.nearu.backend.appointment.AppointmentRepository.AcceptedQuote;
import com.nearu.backend.appointment.AppointmentRepository.AppointmentRow;
import com.nearu.backend.appointment.AppointmentRepository.RequestRow;
import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.servicerequest.ServiceRequestStatus;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T09:00:00Z");
    private static final Instant TOMORROW = NOW.plus(Duration.ofDays(1));
    private static final UUID REQUEST = UUID.randomUUID();
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID PROFESSIONAL = UUID.randomUUID();
    private static final UUID QUOTE = UUID.randomUUID();
    private static final UUID STRANGER = UUID.randomUUID();

    @Mock
    private AppointmentRepository repository;

    private AppointmentService service;

    @BeforeEach
    void setUp() {
        service = new AppointmentService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(repository.findAcceptedQuote(REQUEST)).thenReturn(Optional.of(new AcceptedQuote(QUOTE, 90)));
        lenient().when(repository.changeRequestStatus(any(), any(), any())).thenReturn(1);
    }

    // ---- US11: provider proposes ----

    @Test
    void providerProposesAFutureSlotAfterQuoteAccepted() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);

        service.propose(PROFESSIONAL, REQUEST, TOMORROW);

        RequestRow request = new RequestRow(CUSTOMER, PROFESSIONAL, ServiceRequestStatus.QUOTE_ACCEPTED);
        // End = start + quote duration (90 min); the request stays QUOTE_ACCEPTED until the customer answers
        verify(repository).saveProposal(REQUEST, QUOTE, request, TOMORROW, TOMORROW.plus(Duration.ofMinutes(90)));
        verify(repository, never()).changeRequestStatus(any(), any(), any());
    }

    @Test
    void proposalInThePastIsRefused() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);

        assertError(() -> service.propose(PROFESSIONAL, REQUEST, NOW.minusSeconds(60)), HttpStatus.BAD_REQUEST);
        verify(repository, never()).saveProposal(any(), any(), any(), any(), any());
    }

    @Test
    void proposalBeforeQuoteAcceptedIsRefused() {
        givenRequest(ServiceRequestStatus.QUOTED);

        assertError(() -> service.propose(PROFESSIONAL, REQUEST, TOMORROW), HttpStatus.CONFLICT);
    }

    @Test
    void onlyTheProviderOfTheRequestCanPropose() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);

        assertError(() -> service.propose(STRANGER, REQUEST, TOMORROW), HttpStatus.NOT_FOUND);
        assertError(() -> service.propose(CUSTOMER, REQUEST, TOMORROW), HttpStatus.NOT_FOUND);
    }

    @Test
    void proposalAfterConfirmationIsRefused() {
        givenRequest(ServiceRequestStatus.SCHEDULED);

        assertError(() -> service.propose(PROFESSIONAL, REQUEST, TOMORROW), HttpStatus.CONFLICT);
    }

    // ---- US11: customer confirms or declines ----

    @Test
    void customerConfirmsTheProposedSlot() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);
        givenProposal(TOMORROW);

        service.confirm(CUSTOMER, REQUEST);

        verify(repository).changeRequestStatus(REQUEST, ServiceRequestStatus.QUOTE_ACCEPTED,
                ServiceRequestStatus.SCHEDULED);
    }

    @Test
    void onlyTheCustomerOfTheRequestCanConfirm() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);

        assertError(() -> service.confirm(PROFESSIONAL, REQUEST), HttpStatus.NOT_FOUND);
        assertError(() -> service.confirm(STRANGER, REQUEST), HttpStatus.NOT_FOUND);
        verify(repository, never()).changeRequestStatus(any(), any(), any());
    }

    @Test
    void confirmWithoutProposalIsRefused() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);
        when(repository.findAppointment(REQUEST)).thenReturn(Optional.empty());

        assertError(() -> service.confirm(CUSTOMER, REQUEST), HttpStatus.CONFLICT);
    }

    @Test
    void confirmTwiceIsRefused() {
        givenRequest(ServiceRequestStatus.SCHEDULED);

        assertError(() -> service.confirm(CUSTOMER, REQUEST), HttpStatus.CONFLICT);
    }

    @Test
    void slotAlreadyPassedCannotBeConfirmed() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);
        givenProposal(NOW.minusSeconds(60));

        assertError(() -> service.confirm(CUSTOMER, REQUEST), HttpStatus.CONFLICT);
    }

    @Test
    void customerDeclinesSoTheProviderCanProposeAgain() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);
        givenProposal(TOMORROW);

        service.decline(CUSTOMER, REQUEST);

        verify(repository).deleteProposal(REQUEST);
        verify(repository).recordHistory(eq("APPOINTMENT"), eq(REQUEST), eq("PROPOSED"), eq("DECLINED"),
                eq(CUSTOMER));
        verify(repository, never()).changeRequestStatus(any(), any(), any());

        // The request is still QUOTE_ACCEPTED: a new proposal is allowed
        service.propose(PROFESSIONAL, REQUEST, TOMORROW.plus(Duration.ofDays(1)));
        verify(repository).saveProposal(eq(REQUEST), eq(QUOTE), any(), any(), any());
    }

    // ---- US12: provider marks the job done ----

    @Test
    void providerCompletesAConfirmedAppointment() {
        givenRequest(ServiceRequestStatus.SCHEDULED);

        service.complete(PROFESSIONAL, REQUEST);

        verify(repository).changeRequestStatus(REQUEST, ServiceRequestStatus.SCHEDULED,
                ServiceRequestStatus.COMPLETED);
        verify(repository).markAppointmentCompleted(REQUEST);
    }

    @Test
    void completeBeforeConfirmationIsRefused() {
        givenRequest(ServiceRequestStatus.QUOTE_ACCEPTED);

        assertError(() -> service.complete(PROFESSIONAL, REQUEST), HttpStatus.CONFLICT);
        verify(repository, never()).markAppointmentCompleted(any());
    }

    @Test
    void onlyTheProviderOfTheRequestCanComplete() {
        givenRequest(ServiceRequestStatus.SCHEDULED);

        assertError(() -> service.complete(CUSTOMER, REQUEST), HttpStatus.NOT_FOUND);
        assertError(() -> service.complete(STRANGER, REQUEST), HttpStatus.NOT_FOUND);
    }

    @Test
    void nothingIsPossibleOnACompletedRequest() {
        givenRequest(ServiceRequestStatus.COMPLETED);

        assertError(() -> service.complete(PROFESSIONAL, REQUEST), HttpStatus.CONFLICT);
        assertError(() -> service.propose(PROFESSIONAL, REQUEST, TOMORROW), HttpStatus.CONFLICT);
        assertError(() -> service.confirm(CUSTOMER, REQUEST), HttpStatus.CONFLICT);
        assertError(() -> service.decline(CUSTOMER, REQUEST), HttpStatus.CONFLICT);
        verify(repository, never()).changeRequestStatus(any(), any(), any());
        verify(repository, never()).recordHistory(any(), any(), any(), any(), any());
    }

    @Test
    void unknownRequestIsNotFound() {
        when(repository.lockRequest(REQUEST)).thenReturn(Optional.empty());

        assertError(() -> service.confirm(CUSTOMER, REQUEST), HttpStatus.NOT_FOUND);
    }

    private void givenRequest(ServiceRequestStatus status) {
        when(repository.lockRequest(REQUEST)).thenReturn(Optional.of(new RequestRow(CUSTOMER, PROFESSIONAL, status)));
    }

    private void givenProposal(Instant start) {
        when(repository.findAppointment(REQUEST))
            .thenReturn(Optional.of(new AppointmentRow(start, start.plus(Duration.ofMinutes(90)))));
    }

    private static void assertError(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getStatus()).isEqualTo(expected));
    }
}
