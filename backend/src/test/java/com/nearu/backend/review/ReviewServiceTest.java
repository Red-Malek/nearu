package com.nearu.backend.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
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

import com.nearu.backend.common.error.ApiException;
import com.nearu.backend.review.ReviewRepository.RequestRow;
import com.nearu.backend.servicerequest.ServiceRequestStatus;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    private static final UUID REQUEST = UUID.randomUUID();
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID PROFESSIONAL = UUID.randomUUID();
    private static final UUID APPOINTMENT = UUID.randomUUID();
    private static final UUID STRANGER = UUID.randomUUID();

    @Mock
    private ReviewRepository repository;

    @InjectMocks
    private ReviewService service;

    @Test
    void customerReviewsACompletedJobAndTheAverageIsRefreshed() {
        RequestRow request = givenRequest(ServiceRequestStatus.COMPLETED);
        when(repository.findAppointmentId(REQUEST)).thenReturn(Optional.of(APPOINTMENT));
        when(repository.reviewExists(APPOINTMENT)).thenReturn(false);

        service.create(CUSTOMER, REQUEST, 5, "  Travail propre et rapide.  ");

        // The comment is saved trimmed, then the provider's average and count are recomputed
        verify(repository).insert(APPOINTMENT, request, 5, "Travail propre et rapide.");
        verify(repository).refreshProviderRating(PROFESSIONAL);
    }

    @Test
    void onlyTheCustomerOfTheRequestCanReview() {
        givenRequest(ServiceRequestStatus.COMPLETED);

        assertError(() -> service.create(STRANGER, REQUEST, 4, "Bien."), HttpStatus.NOT_FOUND);
        assertError(() -> service.create(PROFESSIONAL, REQUEST, 4, "Bien."), HttpStatus.NOT_FOUND);
        verifyNothingSaved();
    }

    @Test
    void reviewOnAJobNotCompletedIsRefused() {
        for (ServiceRequestStatus status : new ServiceRequestStatus[] { ServiceRequestStatus.SUBMITTED,
                ServiceRequestStatus.QUOTED, ServiceRequestStatus.QUOTE_ACCEPTED, ServiceRequestStatus.SCHEDULED,
                ServiceRequestStatus.CANCELLED }) {
            givenRequest(status);
            assertError(() -> service.create(CUSTOMER, REQUEST, 4, "Bien."), HttpStatus.CONFLICT);
        }
        verifyNothingSaved();
    }

    @Test
    void secondReviewOnTheSameJobIsRefused() {
        givenRequest(ServiceRequestStatus.COMPLETED);
        when(repository.findAppointmentId(REQUEST)).thenReturn(Optional.of(APPOINTMENT));
        when(repository.reviewExists(APPOINTMENT)).thenReturn(true);

        assertError(() -> service.create(CUSTOMER, REQUEST, 4, "Encore un avis."), HttpStatus.CONFLICT);
        verifyNothingSaved();
    }

    @Test
    void ratingMustBeBetweenOneAndFive() {
        assertError(() -> service.create(CUSTOMER, REQUEST, 0, "Bien."), HttpStatus.BAD_REQUEST);
        assertError(() -> service.create(CUSTOMER, REQUEST, 6, "Bien."), HttpStatus.BAD_REQUEST);
        assertError(() -> service.create(CUSTOMER, REQUEST, null, "Bien."), HttpStatus.BAD_REQUEST);
        verifyNothingSaved();
    }

    @Test
    void commentIsRequiredAndLimited() {
        assertError(() -> service.create(CUSTOMER, REQUEST, 4, "   "), HttpStatus.BAD_REQUEST);
        assertError(() -> service.create(CUSTOMER, REQUEST, 4, null), HttpStatus.BAD_REQUEST);
        assertError(() -> service.create(CUSTOMER, REQUEST, 4, "a".repeat(1001)), HttpStatus.BAD_REQUEST);
        verifyNothingSaved();
    }

    @Test
    void unknownRequestIsNotFound() {
        when(repository.lockRequest(REQUEST)).thenReturn(Optional.empty());

        assertError(() -> service.create(CUSTOMER, REQUEST, 4, "Bien."), HttpStatus.NOT_FOUND);
    }

    private RequestRow givenRequest(ServiceRequestStatus status) {
        RequestRow row = new RequestRow(CUSTOMER, PROFESSIONAL, status);
        when(repository.lockRequest(REQUEST)).thenReturn(Optional.of(row));
        return row;
    }

    private void verifyNothingSaved() {
        verify(repository, never()).insert(any(), any(), anyInt(), anyString());
        verify(repository, never()).refreshProviderRating(any());
    }

    private static void assertError(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                ex -> assertThat(ex.getStatus()).isEqualTo(expected));
    }
}
