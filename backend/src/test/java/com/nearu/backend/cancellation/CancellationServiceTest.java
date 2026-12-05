package com.nearu.backend.cancellation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.nearu.backend.cancellation.CancellationRepository.RequestRow;
import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.servicerequest.ServiceRequestStatus;

@ExtendWith(MockitoExtension.class)
class CancellationServiceTest {

    private static final UUID REQUEST = UUID.randomUUID();
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID PROFESSIONAL = UUID.randomUUID();
    private static final UUID STRANGER = UUID.randomUUID();

    private static final ServiceRequestStatus[] ALLOWED = { ServiceRequestStatus.SUBMITTED,
            ServiceRequestStatus.QUOTED, ServiceRequestStatus.QUOTE_ACCEPTED, ServiceRequestStatus.SCHEDULED };

    private static final ServiceRequestStatus[] REFUSED = { ServiceRequestStatus.COMPLETED,
            ServiceRequestStatus.REJECTED, ServiceRequestStatus.QUOTE_REJECTED, ServiceRequestStatus.CANCELLED,
            ServiceRequestStatus.EXPIRED };

    @Mock
    private CancellationRepository repository;

    @InjectMocks
    private CancellationService service;

    @Test
    void customerCancelsInEveryAllowedStatus() {
        for (ServiceRequestStatus status : ALLOWED) {
            reset(repository);
            givenRequest(status);

            service.cancelByCustomer(CUSTOMER, REQUEST, "  Je n'en ai plus besoin.  ");

            verifyCancelled(status, CUSTOMER, "Je n'en ai plus besoin.");
        }
    }

    @Test
    void providerCancelsInEveryAllowedStatus() {
        for (ServiceRequestStatus status : ALLOWED) {
            reset(repository);
            givenRequest(status);

            service.cancelByProvider(PROFESSIONAL, REQUEST, null);

            verifyCancelled(status, PROFESSIONAL, null);
        }
    }

    @Test
    void cancellationIsRefusedOnceTheRequestIsClosed() {
        for (ServiceRequestStatus status : REFUSED) {
            givenRequest(status);
            assertError(() -> service.cancelByCustomer(CUSTOMER, REQUEST, null), HttpStatus.CONFLICT);
            assertError(() -> service.cancelByProvider(PROFESSIONAL, REQUEST, null), HttpStatus.CONFLICT);
        }
        verify(repository, never()).cancelRequest(any(), any(), any());
    }

    @Test
    void completedJobGivesAClearMessage() {
        givenRequest(ServiceRequestStatus.COMPLETED);

        assertThatThrownBy(() -> service.cancelByCustomer(CUSTOMER, REQUEST, null))
            .hasMessageContaining("Le travail est terminé");
    }

    @Test
    void onlyThePartiesOfTheRequestCanCancel() {
        givenRequest(ServiceRequestStatus.QUOTED);

        assertError(() -> service.cancelByCustomer(STRANGER, REQUEST, null), HttpStatus.NOT_FOUND);
        assertError(() -> service.cancelByProvider(STRANGER, REQUEST, null), HttpStatus.NOT_FOUND);
        // Each one through his own endpoint: the provider is not the customer and vice versa
        assertError(() -> service.cancelByCustomer(PROFESSIONAL, REQUEST, null), HttpStatus.NOT_FOUND);
        assertError(() -> service.cancelByProvider(CUSTOMER, REQUEST, null), HttpStatus.NOT_FOUND);
        verify(repository, never()).cancelRequest(any(), any(), any());
    }

    @Test
    void reasonIsOptionalButLimited() {
        assertError(() -> service.cancelByCustomer(CUSTOMER, REQUEST, "a".repeat(501)), HttpStatus.BAD_REQUEST);

        givenRequest(ServiceRequestStatus.SUBMITTED);
        service.cancelByCustomer(CUSTOMER, REQUEST, "   ");
        verify(repository).cancelRequest(REQUEST, CUSTOMER, null);
    }

    @Test
    void unknownRequestIsNotFound() {
        when(repository.lockRequest(REQUEST)).thenReturn(Optional.empty());

        assertError(() -> service.cancelByCustomer(CUSTOMER, REQUEST, null), HttpStatus.NOT_FOUND);
    }

    @Test
    void canCancelOnlyBeforeTheJobIsDone() {
        for (ServiceRequestStatus status : ALLOWED) {
            assertThat(CancellationService.canCancel(status)).as(status.name()).isTrue();
        }
        for (ServiceRequestStatus status : REFUSED) {
            assertThat(CancellationService.canCancel(status)).as(status.name()).isFalse();
        }
    }

    private void givenRequest(ServiceRequestStatus status) {
        when(repository.lockRequest(REQUEST))
            .thenReturn(Optional.of(new RequestRow(CUSTOMER, PROFESSIONAL, status)));
    }

    /** Request, pending quote and appointment are cancelled together, and the history keeps the old status. */
    private void verifyCancelled(ServiceRequestStatus from, UUID actor, String reason) {
        verify(repository).cancelRequest(REQUEST, actor, reason);
        verify(repository).cancelPendingQuotes(REQUEST);
        verify(repository).cancelAppointment(REQUEST, actor, reason);
        verify(repository).recordHistory(REQUEST, from, actor, reason);
    }

    private static void assertError(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getStatus()).isEqualTo(expected));
    }
}
